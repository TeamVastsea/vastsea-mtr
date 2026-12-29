'use strict';

const editor = { data: null, runs: [], operations: [], sections: [], index: 0, active: null, selection: new Set() };
const sharedTripIds = new Map();
let draggedRoute = '';
let placementPreview;
let pendingRun;
const addDialog = $('add-train-dialog');
const addNumber = $('add-train-number');
const addAcceleration = $('add-train-acceleration');
const deleteDialog = $('delete-train-dialog');
const batchDialog = $('batch-train-dialog');
const session = new URLSearchParams(location.hash.slice(1)).get('session');
const view = new URLSearchParams(location.hash.slice(1)).get('view');

async function api(path, body) {
  const options = { headers: { 'X-Editor-Session': session } };
  if (body) {
    options.method = 'POST';
    options.headers['Content-Type'] = 'application/json';
    options.body = JSON.stringify(body);
  }
  const response = await fetch('api/' + path, options);
  const result = await response.json();
  if (!response.ok) throw Error(result.error);
  return result;
}

function requireRoutable(route) {
  if (route.error) throw Error('交路「' + route.name + '」无法通行。' + route.error);
}

function routeWithPlatforms(routeId, platforms, passPlatforms = {}) {
  return api('route', { routeId, platforms, passPlatforms });
}

function editorField(label, input) {
  const field = make('label', label, 'editor-field');
  field.append(input);
  return field;
}

function editorSelect(items, value = '') {
  const input = make('select', '');
  for (const [id, name] of items) {
    const option = make('option', name);
    option.value = id;
    input.append(option);
  }
  if (value !== '') input.value = value;
  return input;
}

function editorButton(label, action, className) {
  const button = make('button', label, className);
  button.onclick = async () => {
    const feedback = button.closest('dialog')?.querySelector('[data-action-error]') ?? message;
    button.disabled = true;
    try {
      feedback.textContent = '';
      await action();
    } catch (error) {
      feedback.textContent = error.message;
    } finally {
      button.disabled = false;
    }
  };
  return button;
}

function timeInput(value) {
  const input = make('input', '');
  input.placeholder = '08:00:00';
  input.value = value;
  return input;
}

function parseEditorTime(value) {
  const [hours, minutes, seconds = '0'] = value.trim().split(':');
  if (!/^\d{1,2}:\d{2}(?::\d{2})?$/.test(value.trim()) ||
      Number(hours) >= 72 || Number(minutes) >= 60 || Number(seconds) >= 60) {
    throw Error('请输入 00:00 到 71:59:59 的时刻。跨午夜可写为 24:30。');
  }
  return Number(hours) * 3600 + Number(minutes) * 60 + Number(seconds);
}

function renderEditorGraph(reset = false) {
  const section = editor.sections[editor.index];
  if (!section) return;
  const viewport = !reset && project ? { from, span, direction } : null;
  const active = editor.active;
  calculateEditorOutings();
  const trains = sectionTrains(section, editor.runs, editor.data.routes, editor.operations);
  openProject({ name: editor.data.line, start: 0, format: 'MTR', referenceDiagram: 0, defaultInterval: 60,
    stations: section.rows.map(row => ({
      id: row.id, name: row.name, major: true, tracks: row.tracks.map(track => track.name), runtimeToNext: row.runtimeToNext,
    })),
    types: editor.data.routes.map(route => ({ name: route.name })),
    diagrams: [{ name: section.name, trains, deadheads: editorDeadheads(section, trains),
      operationShifts: editor.operations.map(operation => ({
        number: operation.number,
        depot: editor.data.depots.find(depot => depot.id === operation.depotId)?.name,
      })) }],
  });
  $('diagram').replaceChildren(...editor.sections.map((item, index) => {
    const option = make('option', item.name);
    option.value = index;
    return option;
  }));
  $('diagram').value = editor.index;
  if (viewport) {
    setRange(viewport.from, viewport.span);
  } else if (!trains.length) {
    setRange(7 * 3600, 3 * 3600);
  }
  selectTrain(diagram.trains.find(train => train.id === active));
  editor.active = active;
  if (viewport) setDirection(viewport.direction);
  renderRoutePicker();
  updateClearSection();
  renderPlatformOccupancy();
  saveWorkspaceDraft();
}

function updateClearSection() {
  $('clear-section').disabled = !diagram?.trains.length;
}

let pendingTrainRefresh = false;

function scheduleEditorTrainRefresh() {
  if (pendingTrainRefresh) return;
  pendingTrainRefresh = true;
  requestAnimationFrame(() => {
    pendingTrainRefresh = false;
    refreshEditorTrains();
  });
}

function refreshEditorTrains() {
  if (!project) return;
  const section = editor.sections[editor.index];
  const trains = sectionTrains(section, editor.runs, editor.data.routes, editor.operations);
  const active = selected;
  project = normalize({ ...project, diagrams: [{ ...diagram, trains, deadheads: editorDeadheads(section, trains) }] });
  diagram = project.diagrams[0];
  selected = active && diagram.trains.find(train => train.id === active.id
    && train.startRow === active.startRow && train.endRow === active.endRow && train.direction === active.direction);
  updateDiagramRange();
  setRange(from, span);
  showDetails(true);
  showMatches();
  if (!$('operations-view').hidden) renderOperations();
  updateClearSection();
  renderPlatformOccupancy();
  saveWorkspaceDraft();
}

function calculateEditorOutings() {
  refreshAssignedRunMotion(editor.runs, editor.operations, editor.data.depots);
  for (const operation of editor.operations) {
    for (const outing of operation.outings) calculateOuting(operation, outing);
  }
}

function renderRoutePicker() {
  const section = editor.sections[editor.index];
  const container = $('route-picker');
  const routeOptions = editor.data.routes.filter(route => section.routes.includes(route.id));
  const previousRoute = container.querySelector('select')?.value;
  const choice = editorSelect(routeOptions.map(route => [route.id, route.name]),
    routeOptions.some(route => route.id === previousRoute) ? previousRoute : '');
  const place = editorButton('批量放置', () => openBatchPlacement(choice.value), 'primary');
  const draggable = make('button', '拖到运行图');
  draggable.draggable = true;
  draggable.ondragstart = event => {
    draggedRoute = choice.value;
    event.dataTransfer.setData('application/x-mtr-route', draggedRoute);
    event.dataTransfer.effectAllowed = 'copy';
  };
  draggable.ondragend = () => {
    draggedRoute = '';
    clearPlacementPreview();
  };
  container.replaceChildren(editorField('交路', choice), place, draggable);
  container.hidden = $('graph-view').hidden;
}

function openBatchPlacement(routeId) {
  const route = editor.data.routes.find(item => item.id === routeId);
  if (!route || batchDialog.open) return;
  const form = $('batch-train-form');
  const expression = $('batch-departures');
  const trainRule = $('batch-train-number');
  const acceleration = $('batch-train-acceleration');
  acceleration.value = '';
  acceleration.placeholder = 'MTR 默认 ' + route.defaultAcceleration;
  const output = $('batch-preview');
  const submit = form.querySelector('[type=submit]');
  $('batch-train-route').textContent = route.name;

  function preview() {
    try {
      requireRoutable(route);
      const departures = parseBatchDepartures(expression.value, parseEditorTime);
      const numbers = batchNumbers(trainRule.value, departures.length, occupiedTrainNumbers());
      if (!acceleration.checkValidity()) throw Error('请输入 0.40 至 20.00 m/s² 的预设加速度。');
      const sample = index => numbers[index] + ' ' + clock(departures[index]);
      const accelerationPreset = acceleration.value === '' ? undefined : acceleration.valueAsNumber;
      const runtime = runTimes({ route, original: route, start: 0, extra: {}, useMotionTiming: true,
        accelerationPreset }).stopTimes.at(-1).arrive;
      output.textContent = departures.length + ' 个班次 · ' + sample(0)
        + (departures.length > 1 ? ' 至 ' + sample(departures.length - 1) : '') + ' · 预计全程 ' + runtime + ' 秒';
      output.classList.remove('batch-error');
      submit.disabled = false;
      return { departures, numbers, accelerationPreset };
    } catch (error) {
      output.textContent = error.message;
      output.classList.add('batch-error');
      submit.disabled = true;
    }
  }

  form.oninput = preview;
  form.onsubmit = event => {
    event.preventDefault();
    const batch = preview();
    if (!batch) return;
    const runs = batch.departures.map((start, index) => ({
      id: newRunId(), name: batch.numbers[index], start, route, original: route, extra: {},
      useMotionTiming: true, accelerationPreset: batch.accelerationPreset,
    }));
    editor.runs = editor.runs.concat(runs);
    editor.active = runs[0].id;
    editor.selection = new Set(runs.map(run => run.id));
    batchDialog.close();
    canvas.focus({ preventScroll: true });
    renderEditorGraph();
  };
  preview();
  batchDialog.showModal();
}

$('cancel-batch-train').onclick = () => batchDialog.close();

function promptForRun(routeId, time) {
  const route = editor.data.routes.find(item => item.id === routeId);
  if (!route || !editor.sections[editor.index].routes.includes(routeId) || addDialog.open) return;
  pendingRun = { route, time };
  addNumber.value = '';
  addAcceleration.value = '';
  addAcceleration.placeholder = 'MTR 默认 ' + route.defaultAcceleration;
  addNumber.setCustomValidity('');
  $('add-train-time').textContent = route.name + ' · 首站 ' + clock(time);
  $('add-train-path-error').textContent = route.error ? '交路无法通行。' + route.error : '';
  $('add-train-form').querySelector('[type=submit]').disabled = Boolean(route.error);
  addDialog.showModal();
}

$('cancel-add-train').onclick = () => addDialog.close();
addNumber.oninput = () => addNumber.setCustomValidity('');
addDialog.addEventListener('close', () => { pendingRun = undefined; });
$('add-train-form').onsubmit = event => {
  event.preventDefault();
  const name = addNumber.value.trim();
  const error = trainNumberError(name);
  if (error) {
    addNumber.setCustomValidity(error);
    addNumber.reportValidity();
    return;
  }
  if (!pendingRun) return;
  const { route, time } = pendingRun;
  if (route.error) return;
  const id = newRunId();
  const accelerationPreset = addAcceleration.value === '' ? undefined : addAcceleration.valueAsNumber;
  editor.runs.push({ id, name, start: time, route, original: route, extra: {}, useMotionTiming: true, accelerationPreset });
  editor.active = id;
  editor.selection.clear();
  addDialog.close();
  canvas.focus({ preventScroll: true });
  renderEditorGraph();
};

function trainNumberError(number, exceptId) {
  if (!number) return '请输入车次号。';
  if (number.length > 80) return '车次号最多 80 个字符。';
  if (editor.runs.some(run => run.id !== exceptId && run.name === number)
      || editor.operations.some(operation => operation.outings.some(outing => outing.departureNumber === number))) {
    return '车次号已存在。';
  }
  return '';
}

function occupiedTrainNumbers() {
  return new Set([
    ...editor.runs.map(run => run.name),
    ...editor.operations.flatMap(operation => operation.outings.map(outing => outing.departureNumber).filter(Boolean)),
  ]);
}

function newRunId() {
  return Array.from(crypto.getRandomValues(new Uint32Array(4)),
    value => value.toString(16).padStart(8, '0')).join('');
}

function showRunEditor(panel, train, trackActive = true) {
  if (!train) {
    if (trackActive) editor.active = null;
    return;
  }
  const run = editor.runs.find(item => item.id === train.id);
  if (!run) return;
  if (trackActive) editor.active = run.id;
  const name = make('input', '');
  name.value = run.name;
  name.maxLength = 80;
  const start = timeInput(clock(run.start));
  const preset = make('input', '');
  preset.type = 'number';
  preset.min = '0.4';
  preset.max = '20';
  preset.step = '0.01';
  preset.value = run.accelerationPreset ?? '';
  preset.placeholder = run.useMotionTiming ? 'MTR 默认 ' + run.original.defaultAcceleration : '沿用已保存时刻';
  const controls = make('div', '', 'editor-fields');
  const validation = make('p', '', 'editor-note');
  validation.id = trackActive ? 'run-edit-feedback' : 'operation-run-edit-feedback';
  validation.setAttribute('role', 'status');
  name.setAttribute('aria-describedby', validation.id);
  start.setAttribute('aria-describedby', validation.id);
  const selection = trackActive && editor.selection.has(run.id) ? [...editor.selection] : [run.id];
  const remove = editorButton(selection.length > 1 ? '删除所选车次' : '删除车次',
    () => confirmTrainDeletion(selection), 'danger');
  controls.append(editorField('车次名称', name), editorField('首站发车时刻', start),
    editorField('预设加速度（m/s²）', preset), remove, validation);
  const list = make('div', '', 'editor-note');
  const stopLabels = [];
  const updateStopLabels = () => {
    const times = runTimes(run).stopTimes;
    run.route.stops.forEach((stop, index) => {
      stopLabels[index].firstChild.textContent =
        stop.name + ' ' + clock(times[index].arrive) + ' / ' + clock(times[index].depart);
    });
  };
  const apply = (field, update) => {
    const onInput = event => {
      if (event.isComposing) return;
      let error = '';
      try {
        if (update(field.value.trim())) {
          calculateEditorOutings();
          refreshEditorTrains();
          updateStopLabels();
        }
      } catch (problem) {
        error = problem.message;
      }
      field.setCustomValidity(error);
      field.setAttribute('aria-invalid', String(Boolean(error)));
      validation.textContent = name.validationMessage || start.validationMessage;
    };
    field.addEventListener('input', onInput);
    field.addEventListener('compositionend', onInput);
  };
  apply(name, value => {
    const error = trainNumberError(value, run.id);
    if (error) throw Error(error);
    if (value === run.name) return false;
    run.name = value;
    return true;
  });
  apply(start, value => {
    const seconds = parseEditorTime(value);
    if (seconds === run.start) return false;
    run.start = seconds;
    return true;
  });
  preset.onchange = () => {
    if (!preset.reportValidity()) return;
    if (preset.value === '') delete run.accelerationPreset;
    else run.accelerationPreset = preset.valueAsNumber;
    run.useMotionTiming = true;
    preset.placeholder = 'MTR 默认 ' + run.original.defaultAcceleration;
    delete run.savedTiming;
    calculateEditorOutings();
    refreshEditorTrains();
    updateStopLabels();
  };
  const platformInputs = [];
  const dwellInputs = [];
  run.route.stops.forEach((stop, index) => {
    const group = make('div', '', 'editor-fields');
    const choice = editorSelect(stop.platforms.map(option => [option.id, option.name]), stop.platformId);
    platformInputs.push(choice);
    stopLabels.push(editorField(stop.name, choice));
    group.append(stopLabels.at(-1));
    if (index > 0 && index < run.route.stops.length - 1) {
      const dwell = make('input', '');
      dwell.type = 'number';
      dwell.min = '0';
      dwell.max = '86400';
      dwell.step = '1';
      dwell.value = run.extra[index] ?? 0;
      dwellInputs[index] = dwell;
      group.append(editorField('延长停站（秒）', dwell));
    }
    list.append(group);
  });
  list.append(editorButton('更新站台和停站', async () => {
    const extra = {};
    dwellInputs.forEach((field, index) => {
      if (!field.checkValidity() || field.value === '') throw Error('停站延长需为 0 至 86400 秒。');
      extra[index] = Number(field.value);
    });
    const platforms = platformInputs.map(input => input.value);
    const route = platforms.every((id, index) => id === run.route.stops[index].platformId)
      ? run.route : await routeWithPlatforms(run.route.id, platforms, run.route.passPlatforms);
    if (route !== run.route || Object.keys(extra).some(index => extra[index] !== (run.extra[index] ?? 0))) {
      delete run.savedTiming;
    }
    run.route = route;
    run.extra = extra;
    updateSections();
  }));
  updateStopLabels();
  panel.append(controls, list);
}

function confirmTrainDeletion(selection, title = '删除车次', explanation = '', prune = false) {
  const ids = new Set(selection);
  const runs = editor.runs.filter(run => ids.has(run.id));
  if (!runs.length || deleteDialog.open) return;
  $('delete-train-title').textContent = title;
  $('delete-train-note').textContent = explanation;
  $('delete-train-list').replaceChildren(...runs.map(run => make('li', run.name + ' · ' + clock(run.start))));
  $('delete-train-form').onsubmit = event => {
    event.preventDefault();
    deleteDialog.close();
    deleteTrains(ids, prune);
  };
  deleteDialog.showModal();
}

$('cancel-delete-train').onclick = () => deleteDialog.close();

function deleteTrains(ids, prune = false) {
  editor.runs = editor.runs.filter(run => !ids.has(run.id));
  for (const id of ids) unavailableRuns.delete(id);
  editor.operations = editor.operations.filter(operation => {
    const emptied = new Set();
    for (const outing of operation.outings) {
      const remaining = outing.runs.filter(id => !ids.has(id));
      if (remaining.length === outing.runs.length) continue;
      outing.runs = remaining;
      if (!remaining.length) {
        outing.calculation = null;
        outing.transfers = null;
        outing.manualOut = outing.manualIn = null;
        outing.plannedOut = outing.plannedIn = null;
        emptied.add(outing);
      }
    }
    if (prune && emptied.size) operation.outings = operation.outings.filter(outing => !emptied.has(outing));
    return operation.outings.length > 0;
  });
  if (ids.has(editor.active)) editor.active = null;
  for (const id of ids) editor.selection.delete(id);
  updateSections();
  if (!$('operations-view').hidden) renderOperationEditor();
  canvas.focus({ preventScroll: true });
}

function updateSections() {
  const previous = editor.sections[editor.index]?.id;
  editor.sections = railSections(editor.data.routes, editor.runs);
  editor.index = Math.max(0, editor.sections.findIndex(section => section.id === previous));
  renderEditorGraph();
}

async function chooseWorkspaceDraft(draft, tasks) {
  if (!draft || !tasks.length) return draft;
  const dialog = $('saved-task-dialog');
  dialog.oncancel = event => event.preventDefault();
  await new Promise(resolve => {
    dialog.addEventListener('close', resolve, { once: true });
    dialog.showModal();
  });
  return dialog.returnValue === 'draft' ? draft : null;
}

async function loadSavedTasks(tasks, workspace = editor.data, merge = false) {
  const routes = new Map(workspace.routes.map(route => [route.id, route]));
  const existingRuns = new Set(editor.runs.map(run => run.id));
  const seen = new Set([...sharedTripIds.values()].flatMap(ids => [...ids]));
  const overrides = new Map();
  const missing = [];
  const correctedTimes = new Map();
  const runs = await Promise.all(tasks.flatMap(task => task.trips
    .filter(trip => !merge || (!existingRuns.has(trip.id) && !seen.has(trip.id)))
    .map(async trip => {
    const original = routes.get(trip.routeId);
    if (!original || original.error) {
      missing.push(trip.number);
      return null;
    }
    const platforms = original.stops.map(stop => stop.platformId);
    for (const override of trip.platformOverrides ?? []) platforms[override.stopIndex] = override.platformId;
    let route = original;
    if (trip.platformOverrides?.length || Object.keys(trip.passPlatforms ?? {}).length) {
      const key = JSON.stringify([original.id, platforms, trip.passPlatforms]);
      if (!overrides.has(key)) overrides.set(key, routeWithPlatforms(original.id, platforms, trip.passPlatforms).catch(() => null));
      route = await overrides.get(key);
      if (!route) {
        missing.push(trip.number);
        return null;
      }
    }
    const extra = trip.extraDwellSeconds ?? {};
    const calls = trip.stops.filter(stop => stop.kind === 'Stop');
    const savedTiming = calls.length === route.stops.length && calls.every((call, index) => call.platformId === route.stops[index].platformId)
      ? calls.map(call => ({
        arrive: call.arrivalSeconds == null ? null : call.arrivalSeconds - trip.startSeconds,
        depart: call.departureSeconds == null ? null : call.departureSeconds - trip.startSeconds,
      })) : undefined;
    if (!trip.extraDwellSeconds) {
      route.stops.forEach((stop, index) => {
        const call = calls[index];
        if (call?.arrivalSeconds != null && call.departureSeconds != null && index > 0) {
          extra[index] = Math.max(0, call.departureSeconds - call.arrivalSeconds - Math.round(stop.dwellMillis / 1000));
        }
      });
    }
    const run = { id: trip.id, name: trip.number, start: trip.startSeconds, route, original, extra, savedTiming };
    if (trip.useMotionTiming === true) run.useMotionTiming = true;
    if (Number.isFinite(trip.accelerationPreset) && trip.accelerationPreset >= 0.4 && trip.accelerationPreset <= 20) {
      run.accelerationPreset = trip.accelerationPreset;
    }
    if (!task.railTiming && usesLegacyRailTiming(run)) {
      correctedTimes.set(run.id, runTimes(run).stopTimes.at(-1).arrive);
      delete run.savedTiming;
    }
    return run;
  })));
  if (merge && missing.length) throw Error('共享区间包含已失效的交路或站台：' + missing.join('、'));
  editor.data = workspace;
  const mergedRuns = merge ? [...editor.runs, ...runs.filter(Boolean)] : runs.filter(Boolean);
  editor.runs = [...new Map(mergedRuns.map(run => [run.id, run])).values()];
  const available = new Set(editor.runs.map(run => run.id));
  const operationKey = operation => JSON.stringify([operation.depotId, operation.formation, operation.number]);
  const operations = new Map(merge ? editor.operations.map(operation => [operationKey(operation), operation]) : []);
  const addedIds = new Set(runs.filter(Boolean).map(run => run.id));
  for (const task of tasks) {
    for (const operation of task.operations) {
      const key = operationKey(operation);
      if (!operations.has(key)) operations.set(key, { ...operation, outings: [] });
      const outings = operations.get(key).outings;
      for (const outing of operation.outings) {
        const allAvailable = outing.throughTripIds?.every(id => available.has(id));
        const ids = (allAvailable ? outing.throughTripIds : outing.tripIds).filter(id => available.has(id));
        if (!ids.length || (merge && !ids.some(id => addedIds.has(id)))) continue;
        const duplicate = outings.find(item => item.runs.some(id => ids.includes(id)));
        if (duplicate && (!allAvailable || ids.every(id => duplicate.runs.includes(id)))) continue;
        if (duplicate) {
          duplicate.runs = ids;
          delete duplicate.sharedThrough;
          duplicate.calculation = null;
          duplicate.transfers = null;
          continue;
        }
        const fullOuting = !outing.throughTripIds || allAvailable;
        outings.push({ ...newOuting(), sidingId: outing.sidingId, runs: ids,
          departureNumber: outing.depotOutTrainNumber,
          manualOut: outing.depotDepartureSeconds,
          manualIn: outing.sidingReturnSeconds,
          ...(fullOuting && ids.some(id => correctedTimes.has(id)) ? {
            legacyTerminal: correctedTimes.get(ids.at(-1)) ?? null,
            checkLegacyDepotTimes: true,
          } : {}),
          ...(!fullOuting ? { sharedThrough: {
            tripIds: outing.throughTripIds, localIds: outing.tripIds, departureLine: outing.departureLine,
          } } : {}) });
      }
    }
  }
  editor.operations = [...operations.values()].filter(operation => operation.outings.length);
  if (!merge) editor.active = null;
  message.textContent = [
    correctedTimes.size ? '已按实际轨道限速重算 ' + correctedTimes.size + ' 个旧班次。保存任务后应用到游戏。' : '',
    missing.length ? '存档中的部分班次引用了已失效的交路或站台：' + missing.join('、') : '',
  ].filter(Boolean).join(' ');
}

async function addSharedSection(reference) {
  const { task, workspace } = await api('shared-section', reference);
  await loadSavedTasks([task], workspace, true);
  sharedTripIds.set(task.line, new Set(task.trips.map(trip => trip.id)));
  editor.active = reference.tripId;
  editor.sections = railSections(editor.data.routes, editor.runs);
  const run = editor.runs.find(run => run.id === reference.tripId);
  const section = run && editor.sections.findIndex(item => item.routes.includes(run.route.id));
  if (section >= 0) editor.index = section;
  renderOperationEditor();
  message.textContent = '已加载「' + task.line + '」的共享区间，保存时会一起提交。';
}

async function bootEditor() {
  if (!session) throw Error('请先在游戏中选择线路并打开编辑器。');
  if (view === 'tasks') {
    for (const element of document.querySelectorAll('main > :not(#task-list)')) element.hidden = true;
    const list = $('task-list');
    list.hidden = false;
    const rows = $('task-list-rows');
    const status = $('task-list-status');
    async function refreshTasks() {
      const [tasks, mode] = await Promise.all([api('tasks'), api('task-mode')]);
      status.textContent = (mode.depot || '未命名车厂') + ' · ' + (mode.enabled ? '根据运行图运行'
        : tasks.length ? '可启用运行图' : '暂无运行图任务');
      const active = new Map(tasks.filter(task => task.enabledDepots?.[mode.depotId]).map(task => [task.line, task]));
      const official = new Map(tasks.map(task => [task.line, task]));
      rows.replaceChildren(...[...official.values()].map(task => {
        const enabled = active.has(task.line);
        const row = make('tr', '');
        const action = make('td', '');
        const button = make('button', enabled ? '停用' : '启用');
        button.onclick = async () => {
          button.disabled = true;
          try {
            await api('task-mode', { id: (active.get(task.line) ?? task).id, enabled: !enabled });
            await refreshTasks();
          } catch (error) {
            status.textContent = error.message;
            button.disabled = false;
          }
        };
        action.append(button);
        row.append(make('td', task.line), make('td', String(task.trips.length)), make('td', String(task.operations.length)),
          make('td', enabled ? '已启用' : '未启用'), make('td', new Date(task.savedAt).toLocaleString()), action);
        return row;
      }));
    }
    await refreshTasks().catch(error => { status.textContent = error.message; });
    return;
  }
  editor.data = await api('workspace');
  if (editor.data.timeZone) {
    const format = new Intl.DateTimeFormat('zh-CN', {
      timeZone: editor.data.timeZone, hour: '2-digit', minute: '2-digit', second: '2-digit', hourCycle: 'h23',
    });
    const showClock = () => { $('real-clock').textContent = '现实时间 ' + format.format(new Date()); };
    showClock();
    setInterval(showClock, 1_000);
  }
  const latestByLine = new Map();
  for (const task of await api('tasks')) latestByLine.set(task.line, task);
  const saved = [...latestByLine.values()];
  if (saved.length) await loadSavedTasks(saved);
  cleanWorkspace = workspaceDraftContent(true);
  const draft = await chooseWorkspaceDraft(readWorkspaceDraft(), saved);
  if (draft) {
    editor.runs = draft.runs;
    editor.operations = draft.operations;
    editor.active = draft.active;
    for (const [line, ids] of Object.entries(draft.shared ?? {})) sharedTripIds.set(line, new Set(ids));
    await reconcileWorkspace(editor.data);
  }
  editor.sections = railSections(editor.data.routes, editor.runs);
  if (!editor.sections.length) throw Error('该线路没有可显示的轨道区段。');
  if (draft) editor.index = Math.max(0, editor.sections.findIndex(section => section.id === draft.section));
  renderEditorGraph(true);
  if (draft?.viewport) {
    setRange(draft.viewport.from, draft.viewport.span);
    setDirection(draft.viewport.direction);
    if (draft.operationsVisible) $('show-operations').click();
  }
  $('export-timetable').disabled = false;
  $('save-timetable').disabled = false;
  initWorkspaceSync();
}

$('diagram').onchange = event => {
  if (!editor.data) return;
  editor.index = Number(event.target.value);
  renderEditorGraph();
};
function placementAt(routeId, localX) {
  const section = editor.sections[editor.index];
  const route = editor.data.routes.find(candidate => candidate.id === routeId);
  if (!section?.routes.includes(routeId) || !route) return;
  const plot = layout();
  const seconds = from + Math.max(0, Math.min(1, (localX - plot.left) / plot.plotWidth)) * span;
  if (route.error) {
    return { time: Math.min(72 * 3600 - 1, Math.max(0, Math.round(seconds / 60) * 60)), anchor: 0, trains: [] };
  }
  const temporary = { id: '', name: '', route, original: route, start: 0, extra: {}, useMotionTiming: true };
  const trains = sectionTrains(section, [temporary], editor.data.routes, []);
  const anchor = Math.min(...trains.flatMap(train =>
    train.stops.flatMap(stop => stop.depart ?? stop.arrive ?? [])));
  if (!Number.isFinite(anchor)) return;
  const time = Math.min(72 * 3600 - 1, Math.max(0, Math.round(seconds / 60) * 60 - anchor));
  return { time, anchor, trains };
}

function clearPlacementPreview() {
  if (!placementPreview) return;
  placementPreview = undefined;
  queueRender();
}

function drawPlacementPreview(vertices, labels, plot) {
  if (!placementPreview) return;
  const { time, anchor, trains } = placementPreview;
  const ink = '#285175';
  const guideTime = dayTime(time + anchor);
  const guide = plot.x(guideTime);
  line(vertices, guide, plot.top - 12, guide, plot.bottom + 8, 1, ink, 0.55);
  label(labels, 'annotation', clock(guideTime), Math.max(plot.left + 4, Math.min(guide + 6, plot.right - 68)),
    plot.top - 24, ink);
  for (const train of trains) {
    let previous;
    for (const [order, stop] of train.stops.entries()) {
      const arrival = stop.arrive ?? stop.depart;
      if (arrival == null) continue;
      const row = train.direction ? train.stops.length - 1 - order : order;
      const y = plot.y(row);
      const start = [arrival + time, y];
      const end = [(stop.depart ?? arrival) + time, y];
      const draw = (a, b) => forEachDaySegment(a, b, (first, last) =>
        dashedLine(vertices, [plot.x(first[0]), first[1]], [plot.x(last[0]), last[1]], 2.4, ink, 0.88, plot.left, plot.right));
      if (previous) draw(previous, start);
      if (start[0] !== end[0]) draw(start, end);
      const x = plot.x(dayTime(start[0]));
      if (x >= plot.left && x <= plot.right) ring(vertices, x, y, 2.8, ink, 0.88);
      previous = end;
    }
  }
}

canvas.addEventListener('dragover', event => {
  if (!draggedRoute || !event.dataTransfer.types.includes('application/x-mtr-route')) return;
  const placement = placementAt(draggedRoute, event.offsetX);
  if (!placement) return;
  event.preventDefault();
  event.dataTransfer.dropEffect = 'copy';
  placementPreview = placement;
  queueRender();
});
canvas.addEventListener('dragleave', clearPlacementPreview);
canvas.addEventListener('drop', event => {
  const routeId = event.dataTransfer.getData('application/x-mtr-route');
  if (!routeId) return;
  event.preventDefault();
  const placement = placementAt(routeId, event.offsetX);
  clearPlacementPreview();
  if (placement) promptForRun(routeId, placement.time);
});
$('show-operations').onclick = () => {
  showView(true);
  $('route-picker').hidden = true;
  if (editor.data) renderOperationEditor();
};
$('show-graph').onclick = () => {
  showView(false);
  $('route-picker').hidden = !editor.data;
  if (editor.data) renderEditorGraph();
};
const editorReady = bootEditor().catch(error => { message.textContent = error.message; });
