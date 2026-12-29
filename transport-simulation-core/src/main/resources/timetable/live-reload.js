'use strict';

const loadedEditorRevision = document.currentScript.dataset.revision;
const reloadDraftKey = 'mtr-timetable-dev:' + session;

async function checkEditorRevision() {
  try {
    if (!editor.data || document.hidden || document.querySelector('dialog[open]')
        || document.activeElement?.matches('input, select, textarea, [contenteditable]')) return;
    const response = await fetch('dev/revision');
    if (!response.ok || (await response.json()).revision === loadedEditorRevision) return;
    if (document.querySelector('dialog[open]')
        || document.activeElement?.matches('input, select, textarea, [contenteditable]')) return;
    sessionStorage.setItem(reloadDraftKey, JSON.stringify({
      runs: editor.runs,
      operations: editor.operations.map(operation => ({
        ...operation, outings: operation.outings.map(({ calculation, transfers, ...outing }) => ({
          ...outing, calculation: calculation?.status ? {
            key: calculation.key, status: calculation.status, outbound: calculation.outbound, inbound: calculation.inbound,
          } : null,
        })),
      })),
      section: editor.sections[editor.index]?.id,
      active: editor.active,
      selection: [...editor.selection],
      viewport: { from, span, direction },
      operationsVisible: !$('operations-view').hidden,
    }));
    location.reload();
  } catch (error) {
    console.warn('Editor reload deferred:', error);
  }
}

async function restoreReloadDraft() {
  try {
    const saved = sessionStorage.getItem(reloadDraftKey);
    if (!saved) return;
    const draft = JSON.parse(saved);
    editor.runs = draft.runs;
    editor.operations = draft.operations;
    for (const operation of editor.operations) {
      for (const outing of operation.outings) {
        if (outing.calculation) outing.calculation.result = Promise.resolve(outing.calculation.status);
      }
    }
    editor.active = draft.active;
    editor.selection = new Set(draft.selection);
    editor.sections = railSections(editor.data.routes, editor.runs);
    editor.index = Math.max(0, editor.sections.findIndex(section => section.id === draft.section));
    renderEditorGraph();
    setRange(draft.viewport.from, draft.viewport.span);
    setDirection(draft.viewport.direction);
    if (draft.operationsVisible) $('show-operations').click();
    sessionStorage.removeItem(reloadDraftKey);
  } catch (error) {
    console.warn('Editor reload draft:', error);
  }
}

(async function watchEditor() {
  await editorReady;
  if (editor.data) await restoreReloadDraft();
  async function poll() {
    await checkEditorRevision();
    setTimeout(poll, 1500);
  }
  setTimeout(poll, 1500);
})();
