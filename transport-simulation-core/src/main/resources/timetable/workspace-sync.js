'use strict';

let draftKey;
let lastDraft;
let draftReady = false;
let cleanWorkspace;
let sharedDraftKey;
let pendingWorkspace = false;
let workspaceStale = false;
let forceWorkspaceRefresh = false;
let refreshingWorkspace = false;
const unavailableRuns = new Set();

function workspaceDraftContent(editOnly = false, workspace = editor) {
  return JSON.stringify({
    runs: editOnly ? workspace.runs.map(({ route, original, ...run }) => ({
      ...run, routeId: original.id, passPlatforms: route.passPlatforms ?? {},
      platforms: route.stops.map((stop, index) => stop.platformId === original.stops[index]?.platformId
        ? null : stop.platformId),
    })) : workspace.runs,
    operations: workspace.operations.map(operation => ({
      ...operation, outings: operation.outings.map(({ calculation, transfers, plannedOut, plannedIn, ...outing }) => ({
        ...outing, plannedOut: outing.manualOut ?? null, plannedIn: outing.manualIn ?? null,
      })),
    })),
    shared: workspace === editor ? Object.fromEntries([...sharedTripIds].map(([line, ids]) => [line, [...ids]]))
      : workspace.shared ?? {},
  });
}

function applyWorkspaceSync(change) {
  const wasClean = draftReady && workspaceDraftContent(true) === cleanWorkspace;
  change();
  if (wasClean) cleanWorkspace = workspaceDraftContent(true);
}

function clearWorkspaceDraft() {
  localStorage.removeItem(draftKey);
  sessionStorage.removeItem(sharedDraftKey);
  lastDraft = undefined;
  $('draft-state').textContent = '本地缓存已清除';
}

function clearSubmittedDraft(submitted) {
  if (!draftKey) return;
  cleanWorkspace = submitted;
  try {
    clearWorkspaceDraft();
  } catch {
    $('draft-state').textContent = '本地缓存清除失败';
  }
  saveWorkspaceDraft();
}

function saveWorkspaceDraft() {
  if (!draftReady) return;
  try {
    const dirty = workspaceDraftContent(true) !== cleanWorkspace;
    $('discard-timetable').disabled = !dirty || $('save-timetable').disabled;
    if (!dirty) {
      if (lastDraft && localStorage.getItem(draftKey) === lastDraft) clearWorkspaceDraft();
      lastDraft = undefined;
      return;
    }
    let sharedDraftId;
    // Shared imports belong to the server session that loaded them.
    if (sharedTripIds.size) {
      sharedDraftId = sessionStorage.getItem(sharedDraftKey);
      if (!sharedDraftId || sharedDraftId.startsWith('{')) {
        sharedDraftId = Array.from(crypto.getRandomValues(new Uint32Array(4))).join('-');
      }
    }
    const draft = JSON.stringify({
      ...JSON.parse(workspaceDraftContent()),
      section: editor.sections[editor.index]?.id,
      active: editor.active,
      viewport: { from, span, direction },
      operationsVisible: !$('operations-view').hidden,
      sharedDraftId,
    });
    if (draft === lastDraft) return;
    localStorage.setItem(draftKey, draft);
    if (sharedDraftId) sessionStorage.setItem(sharedDraftKey, sharedDraftId);
    lastDraft = draft;
    $('draft-state').textContent = '缓存已保存';
  } catch {
    $('draft-state').textContent = '缓存保存失败';
  }
}

function readWorkspaceDraft() {
  if (!editor.data.draftScope) return null;
  draftKey = 'mtr-timetable:draft:v1:' + JSON.stringify(editor.data.draftScope);
  sharedDraftKey = draftKey + ':shared:' + session;
  try {
    const shared = sessionStorage.getItem(sharedDraftKey);
    const stored = localStorage.getItem(draftKey);
    const legacyShared = shared?.startsWith('{');
    const draft = JSON.parse(legacyShared ? shared : stored);
    if (!draft || !Array.isArray(draft.runs) || !Array.isArray(draft.operations)) return null;
    if (draft.sharedDraftId && draft.sharedDraftId !== shared) return null;
    if (workspaceDraftContent(true, draft) === cleanWorkspace) {
      if (legacyShared) sessionStorage.removeItem(sharedDraftKey);
      else if (localStorage.getItem(draftKey) === stored) {
        localStorage.removeItem(draftKey);
        sessionStorage.removeItem(sharedDraftKey);
      }
      return null;
    }
    return draft;
  } catch {
    $('draft-state').textContent = '无法读取本地缓存';
    return null;
  }
}

async function reconcileWorkspace(data) {
  const routes = new Map(data.routes.map(route => [route.id, route]));
  const overrides = new Map();
  const updates = [];
  unavailableRuns.clear();
  for (const run of editor.runs) {
    const base = routes.get(run.original.id);
    const previousRoute = run.route;
    const original = run.original.stops;
    if (!base || base.error || original.length !== base.stops.length
        || original.some((stop, index) => stop.stationId !== base.stops[index].stationId)) {
      unavailableRuns.add(run.id);
      continue;
    }
    const platforms = base.stops.map((stop, index) => previousRoute.stops[index].platformId === original[index].platformId
      ? stop.platformId : previousRoute.stops[index].platformId);
    let route = base;
    const passPlatforms = previousRoute.passPlatforms;
    if (platforms.some((id, index) => id !== base.stops[index].platformId) || Object.keys(passPlatforms ?? {}).length) {
      const key = JSON.stringify([base.id, platforms, passPlatforms]);
      if (!overrides.has(key)) overrides.set(key, routeWithPlatforms(base.id, platforms, passPlatforms).catch(() => null));
      route = await overrides.get(key);
    }
    if (!route) {
      unavailableRuns.add(run.id);
      continue;
    }
    updates.push({ run, previousRoute, original: base, route });
  }
  applyWorkspaceSync(() => {
    for (const { run, previousRoute, original, route } of updates) {
      if (run.route !== previousRoute) continue;
      run.original = original;
      run.route = route;
    }
    editor.data = data;
  });
}

function setWorkspaceStatus(text, state) {
  const status = $('workspace-state');
  status.textContent = text;
  status.dataset.state = state;
}

function refreshWhenIdle() {
  if (!pendingWorkspace || refreshingWorkspace || document.querySelector('dialog[open]') || draggedRoute || drag || operationDrag
      || document.activeElement?.matches('input:not([type=range]), select, textarea, [contenteditable]')) return;
  pendingWorkspace = false;
  refreshingWorkspace = true;
  (async () => {
    const data = await api('workspace');
    const prior = JSON.stringify(editor.data);
    if (forceWorkspaceRefresh || prior !== JSON.stringify(data)) {
      forceWorkspaceRefresh = false;
      await reconcileWorkspace(data);
      connectionTimes.clear();
      transferPaths.clear();
      for (const operation of editor.operations) {
        for (const outing of operation.outings) {
          outing.calculation = null;
          outing.transfers = null;
        }
      }
      updateSections();
      if (!$('operations-view').hidden) renderOperationEditor();
    }
    workspaceStale = false;
    setWorkspaceStatus(unavailableRuns.size ? unavailableRuns.size + ' 班需检查交路或站台' : '游戏数据已连接',
      unavailableRuns.size ? 'warning' : 'connected');
  })().catch(error => {
    workspaceStale = true;
    setWorkspaceStatus(error.message || '游戏数据同步失败', 'warning');
  }).finally(() => {
    refreshingWorkspace = false;
    refreshWhenIdle();
  });
}

async function watchWorkspace() {
  let revision;
  while (true) {
    try {
      const response = await fetch('api/updates', { headers: { 'X-Editor-Session': session } });
      if (response.status === 401) {
        setWorkspaceStatus('会话已过期，请从游戏重新打开', 'warning');
        return;
      }
      if (!response.ok) throw Error('实时同步暂不可用');
      const {revision: next} = await response.json();
      if (next !== revision) {
        forceWorkspaceRefresh ||= revision != null || workspaceStale;
        revision = next;
        pendingWorkspace = true;
        refreshWhenIdle();
      }
      if (!unavailableRuns.size) setWorkspaceStatus('游戏数据已连接', 'connected');
      await new Promise(resolve => setTimeout(resolve, 2000));
      continue;
    } catch {
      // A disconnected server is retried with the same editor session.
    }
    setWorkspaceStatus('正在重新连接游戏', 'warning');
    revision = undefined;
    await new Promise(resolve => setTimeout(resolve, 2500));
  }
}

function initWorkspaceSync() {
  if (!draftKey) return;
  draftReady = true;
  saveWorkspaceDraft();
  addEventListener('pagehide', saveWorkspaceDraft);
  for (const event of ['focusout', 'pointerup', 'dragend', 'close']) {
    document.addEventListener(event, () => setTimeout(refreshWhenIdle, 0), true);
  }
  watchWorkspace();
}

const discardTimetableDialog = $('discard-timetable-dialog');
$('discard-timetable').onclick = () => {
  $('discard-timetable-error').textContent = '';
  discardTimetableDialog.showModal();
};
$('cancel-discard-timetable').onclick = () => discardTimetableDialog.close();
$('discard-timetable-form').onsubmit = event => {
  event.preventDefault();
  try {
    clearWorkspaceDraft();
    // The pagehide handler must not write the discarded edits back to storage.
    draftReady = false;
    location.reload();
  } catch (error) {
    $('discard-timetable-error').textContent = '无法清除本地缓存：' + error.message;
  }
};

$('clear-section').onclick = () => {
  const section = editor.sections[editor.index];
  const ids = new Set(sectionTrains(section, editor.runs, editor.data.routes, []).map(train => train.id));
  confirmTrainDeletion(ids, '清空当前区段', '贯穿其他区段的班次会一并删除。', true);
};
