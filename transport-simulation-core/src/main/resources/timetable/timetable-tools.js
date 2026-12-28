'use strict';

const clipboardFormat = 'mtr-timetable/clipboard-v1';
let pastingTrains = false;

function canUseTrainClipboard(event) {
  return editor.data && event.clipboardData && !document.querySelector('dialog[open]')
    && !event.target.closest?.('input, textarea, select, [contenteditable]')
    && !window.getSelection()?.toString();
}

document.addEventListener('copy', event => {
  if (!canUseTrainClipboard(event)) return;
  const inOccupancy = !$('occupancy-view').hidden;
  const selectedIds = inOccupancy ? occupancy.selectedRuns : editor.selection.size ? editor.selection : new Set([editor.active]);
  const runs = editor.runs.filter(run => selectedIds.has(run.id)).sort((a, b) => a.start - b.start);
  if (!runs.length) return;
  const trips = runs.map(run => ({
    name: run.name, start: run.start, routeId: run.route.id,
    platforms: run.route.stops.map(stop => stop.platformId), passPlatforms: run.route.passPlatforms, extra: run.extra,
  }));
  event.clipboardData.setData('text/plain', JSON.stringify({ format: clipboardFormat, trips }));
  event.preventDefault();
  const feedback = inOccupancy ? occupancyFeedback : message;
  feedback.textContent = '已复制 ' + trips.length + ' 个班次。';
});

document.addEventListener('paste', async event => {
  if (!canUseTrainClipboard(event)) return;
  let data;
  try {
    data = JSON.parse(event.clipboardData.getData('text/plain'));
  } catch {
    return;
  }
  if (data?.format !== clipboardFormat) return;
  event.preventDefault();
  if (pastingTrains) return;
  pastingTrains = true;
  try {
    if (!Array.isArray(data.trips) || !data.trips.length) throw Error('剪贴板中没有班次。');
    const runs = [];
    for (const trip of data.trips) {
      const original = editor.data.routes.find(route => route.id === trip?.routeId);
      if (!original) throw Error('剪贴板中的交路不在当前线路中。');
      requireRoutable(original);
      if (typeof trip.name !== 'string' || !Number.isInteger(trip.start) || trip.start < 0
          || trip.start >= 72 * 3600 || !Array.isArray(trip.platforms)
          || trip.platforms.length !== original.stops.length
          || !trip.platforms.every(id => typeof id === 'string')) {
        throw Error('剪贴板中的班次数据无效。');
      }
      const extra = {};
      for (let index = 1; index < original.stops.length - 1; index++) {
        const value = trip.extra?.[index];
        if (Number.isInteger(value) && value >= 0 && value <= 86400) extra[index] = value;
      }
      const route = trip.platforms.every((id, index) => id === original.stops[index].platformId)
          && !Object.keys(trip.passPlatforms ?? {}).length
        ? original : await routeWithPlatforms(original.id, trip.platforms, trip.passPlatforms);
      runs.push({ id: newRunId(), name: trip.name, start: trip.start, route, original, extra });
    }
    if (!document.querySelector('dialog[open]')) openPasteTrains(runs);
  } catch (error) {
    const feedback = $('occupancy-view').hidden ? message : occupancyFeedback;
    feedback.textContent = error.message;
  } finally {
    pastingTrains = false;
  }
});

function openPasteTrains(copiedRuns) {
  const dialog = $('paste-trains-dialog');
  const form = $('paste-trains-form');
  const offset = $('paste-offset');
  const status = $('paste-status');
  const rows = copiedRuns.map(run => {
    const row = make('tr', '');
    const time = make('td', '', 'time');
    const cell = make('td', '');
    const name = make('input', '');
    name.required = true;
    name.maxLength = 80;
    name.value = run.name;
    name.setAttribute('aria-label', run.name + ' 的新车次号');
    const error = make('span', '', 'paste-error');
    error.id = 'paste-error-' + run.id;
    name.setAttribute('aria-describedby', error.id);
    cell.append(name, error);
    row.append(make('td', run.name), time, cell);
    return { run, name, time, row, error };
  });
  $('paste-trains-rows').replaceChildren(...rows.map(item => item.row));
  offset.value = '60';
  status.textContent = '';
  function validate() {
    const existing = occupiedTrainNumbers();
    const counts = new Map();
    for (const { name } of rows) {
      const number = name.value.trim();
      counts.set(number, (counts.get(number) ?? 0) + 1);
    }
    for (const { run, name, time, error: note } of rows) {
      const start = run.start + offset.valueAsNumber * 60;
      time.textContent = Number.isInteger(start) && start >= 0 && start < 72 * 3600 ? clock(start) : '—';
      const number = name.value.trim();
      let error = '';
      if (!number) error = '请输入车次号。';
      else if (number.length > 80) error = '车次号最多 80 个字符。';
      else if (existing.has(number)) error = '车次号已存在。';
      else if (counts.get(number) > 1) error = '本批次车次号重复。';
      note.textContent = error;
      note.hidden = !error;
      name.setCustomValidity(error);
      name.setAttribute('aria-invalid', String(Boolean(error)));
    }
  }
  form.oninput = validate;
  form.onsubmit = event => {
    event.preventDefault();
    validate();
    if (!form.reportValidity()) return;
    const delta = offset.valueAsNumber * 60;
    if (rows.some(({ run }) => run.start + delta < 0 || run.start + delta >= 72 * 3600)) {
      status.textContent = '粘贴后的首站时刻须在 00:00 至 71:59:59 内。';
      return;
    }
    const copies = rows.map(({ run, name }) => ({
      ...run, id: newRunId(), name: name.value.trim(), start: run.start + delta, extra: { ...run.extra },
    }));
    editor.runs.push(...copies);
    editor.active = copies[0].id;
    editor.selection = new Set(copies.map(run => run.id));
    dialog.close();
    const inOccupancy = !$('occupancy-view').hidden;
    if (inOccupancy) {
      occupancy.selected = null;
      selectOccupancyRuns(copies.map(run => run.id));
      const start = Math.min(...copies.map(run => run.start));
      if (start < occupancy.start || start >= occupancy.start + occupancy.span) occupancy.start = start - occupancy.span / 4;
    }
    updateSections();
    if (inOccupancy) {
      occupancyFeedback.textContent = '已粘贴 ' + copies.length + ' 个班次。';
      $('occupancy-viewport').focus({ preventScroll: true });
    }
    if (!$('operations-view').hidden) renderOperationEditor();
  };
  validate();
  dialog.showModal();
  rows[0].name.select();
}

$('cancel-paste-trains').onclick = () => $('paste-trains-dialog').close();

function timetableDocument(workspace, runs, sections, operations) {
  const byId = new Map(runs.map(run => [run.id, run]));
  const timingById = new Map(runs.map(run => [run.id, runTimes(run)]));
  const errors = [];
  const sectionByLink = new Map();
  for (const section of sections) {
    section.rows.slice(1).forEach((row, index) => {
      sectionByLink.set(stationLink(section.rows[index].id, row.id), section.id);
    });
  }
  const trips = chronologicalRunIds([...byId.keys()], byId).map(id => {
    const run = byId.get(id);
    const timing = timingById.get(id);
    const points = stationVisits(run.route, timing.stopTimes, timing.legStarts);
    const sectionIds = [];
    points.slice(1).forEach((point, index) => {
      const sectionId = sectionByLink.get(stationLink(points[index].stationId, point.stationId));
      if (sectionId != null && sectionIds.at(-1) !== sectionId) sectionIds.push(sectionId);
    });
    return {
      id, number: run.name, routeId: run.route.id, startSeconds: run.start, sectionIds,
      extraDwellSeconds: run.extra,
      ...(run.useMotionTiming ? { useMotionTiming: true, accelerationPreset: run.accelerationPreset } : {}),
      stops: points.map(point => ({ stationId: point.stationId, platformId: point.platformId ?? null,
        kind: point.kind, arrivalSeconds: point.arrive, departureSeconds: point.depart })),
      ...(Object.keys(run.route.passPlatforms ?? {}).length ? { passPlatforms: run.route.passPlatforms } : {}),
      platformOverrides: run.route.stops.flatMap((stop, index) => stop.platformId === run.original.stops[index].platformId
        ? [] : [{ stopIndex: index, platformId: stop.platformId }]),
    };
  });
  const duties = operations.map(operation => {
    const outings = operation.outings.filter(outing => outing.runs.length > 0).map(outing => {
      const tripIds = chronologicalRunIds(outing.runs, byId);
      const first = byId.get(tripIds[0]);
      const last = byId.get(tripIds.at(-1));
      if (!outing.sidingId || outing.plannedOut == null || outing.plannedIn == null) {
        errors.push(operation.number + '（' + first.name + '）缺少侧线或出入库时刻。');
      }
      const failed = new Map((outing.transfers?.errors ?? []).map(item => [item.beforeId, item.error]));
      for (let index = 1; index < tripIds.length; index++) {
        const before = byId.get(tripIds[index - 1]);
        const after = byId.get(tripIds[index]);
        const arrive = timingById.get(before.id).stopTimes.at(-1).arrive;
        if (after.start < arrive) {
          errors.push(operation.number + ' 的 ' + after.name + ' 于 ' + clock(after.start)
            + ' 发车，早于 ' + before.name + ' 于 ' + clock(arrive) + ' 到达。');
        } else if (failed.has(before.id)) {
          errors.push(operation.number + ' 的 ' + before.name + ' → ' + after.name + ' 回送失败。' + failed.get(before.id));
        }
      }
      const through = outing.sharedThrough;
      if (through && (tripIds.length !== through.localIds.length || tripIds.some((id, index) => id !== through.localIds[index]))) {
        errors.push(operation.number + ' 的跨线路运用已变更，请加载完整接续区间后再保存。');
      }
      return { depotId: operation.depotId, sidingId: outing.sidingId, tripIds,
        ...(through ? { throughTripIds: through.tripIds, departureLine: through.departureLine } : {}),
        depotDepartureSeconds: outing.plannedOut, sidingReturnSeconds: outing.plannedIn,
        ...(outing.departureNumber ? { depotOutTrainNumber: outing.departureNumber, depotOutServiceType: '回送' } : {}),
        first: first.name, last: last.name, firstStart: first.start };
    }).sort((a, b) => (a.depotDepartureSeconds ?? a.firstStart) - (b.depotDepartureSeconds ?? b.firstStart));
    for (let index = 1; index < outings.length; index++) {
      const before = outings[index - 1], after = outings[index];
      if (before.sidingReturnSeconds != null && after.depotDepartureSeconds != null
          && after.depotDepartureSeconds < before.sidingReturnSeconds) {
        errors.push(operation.number + ' 的 ' + after.first + ' 于 ' + operationClock(after.depotDepartureSeconds)
          + ' 出库，早于 ' + before.last + ' 于 ' + operationClock(before.sidingReturnSeconds) + ' 返回侧线。');
      }
    }
    return { number: operation.number, depotId: operation.depotId, formation: operation.formation,
      outings: outings.map(({ first, last, firstStart, ...outing }) => outing) };
  }).filter(operation => operation.outings.length > 0);
  return { errors, document: { format: 'mtr-timetable', version: 1, line: workspace.line, timeUnit: 'seconds',
    railTiming: 'directional-speed-limit',
    sections: sections.map(section => ({ id: section.id, name: section.name, stationIds: section.rows.map(row => row.id) })),
    trips, operations: duties } };
}

async function prepareTimetable() {
  if (!editor.runs.length) throw Error('请先添加班次。');
  if (workspaceStale) throw Error('游戏数据更新失败，待同步后重试。');
  if (unavailableRuns.size) throw Error('有班次引用已变更的交路或站台，请检查后重试。');
  refreshAssignedRunMotion(editor.runs, editor.operations, editor.data.depots);
  const calculations = editor.operations.flatMap(operation =>
    operation.outings.flatMap(outing => {
      const depot = calculateOuting(operation, outing);
      return [depot?.result, outing.transfers?.result].filter(Boolean);
    }));
  await Promise.all(calculations);
  const result = timetableDocument(editor.data, editor.runs, editor.sections, editor.operations);
  if (result.errors.length) throw Error('请先修正运行图\n' + result.errors.join('\n'));
  return result.document;
}

async function downloadTimetable() {
  const timetable = await prepareTimetable();
  const blob = new Blob([JSON.stringify(timetable, null, 2) + '\n'], { type: 'application/json' });
  const url = URL.createObjectURL(blob);
  const link = make('a', '');
  link.href = url;
  link.download = editor.data.line.replace(/[\\/:*?"<>|]/g, '_') + '.mtr-timetable.json';
  document.body.append(link);
  link.click();
  link.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
  message.textContent = '已下载 ' + link.download;
}

async function saveTimetable() {
  const document = await prepareTimetable();
  const shared = Object.fromEntries([...sharedTripIds].map(([line, ids]) => [line, [...ids]]));
  const submitted = workspaceDraftContent(true);
  const tasks = await api('tasks', { document, shared });
  clearSubmittedDraft(submitted);
  message.textContent = '已保存 ' + tasks.map(task => task.line).join('、') + ' 的正式运行图。已启用的车厂可在仪表板刷新运行图。';
}

$('save-timetable').onclick = async () => {
  const button = $('save-timetable');
  button.disabled = $('discard-timetable').disabled = true;
  try {
    message.textContent = '';
    await saveTimetable();
  } catch (error) {
    message.textContent = error.message;
  } finally {
    button.disabled = false;
    saveWorkspaceDraft();
  }
};

$('export-timetable').onclick = async () => {
  const button = $('export-timetable');
  button.disabled = true;
  try {
    await downloadTimetable();
  } catch (error) {
    message.textContent = error.message;
  } finally {
    button.disabled = false;
  }
};
