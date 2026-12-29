'use strict';

const connectionTimes = new Map();

function bindOperation(number, depotId, formation) {
  if (!number || !formation || !depotId) throw Error('请填写运用番号、车厂和编组号。');
  if (editor.operations.some(operation => operation.number === number)) throw Error('运用番号已经存在。');
  if (editor.operations.some(operation => operation.depotId === depotId && operation.formation === formation)) {
    throw Error('该车厂的编组已经绑定到另一个运用番号。');
  }
  editor.operations.push({ number, depotId, formation, outings: [newOuting()] });
}

function newOuting() {
  return { sidingId: '', runs: [], plannedOut: null, plannedIn: null, calculation: null };
}

function connectionTime(depotId, sidingId, platformId, outbound) {
  const params = { depotId, sidingId, platformId, outbound };
  const key = JSON.stringify(params);
  if (!connectionTimes.has(key)) {
    connectionTimes.set(key, api('connection', params).catch(error => {
      connectionTimes.delete(key);
      throw error;
    }));
  }
  return connectionTimes.get(key);
}

function calculateOuting(operation, outing, retry = false) {
  const runs = new Map(editor.runs.map(run => [run.id, run]));
  const ids = chronologicalRunIds(outing.runs, runs);
  calculateTransfers(outing, ids, runs, retry);
  if (!ids.length || !outing.sidingId) {
    if (outing.calculation) {
      outing.calculation = null;
      outing.plannedOut = outing.plannedIn = null;
    }
    return null;
  }
  const first = runs.get(ids[0]);
  const last = runs.get(ids.at(-1));
  const departureTime = first.start;
  const origin = first.route.stops[0].platformId;
  const destination = last.route.stops.at(-1).platformId;
  const terminalTime = runTimes(last).stopTimes.at(-1).arrive;
  const key = JSON.stringify([operation.depotId, outing.sidingId, first.id, departureTime, origin, last.id, terminalTime, destination]);
  if (!retry && outing.calculation?.key === key) return outing.calculation;
  outing.plannedOut = outing.plannedIn = null;
  const calculation = { key };
  outing.calculation = calculation;
  calculation.result = Promise.all([
    connectionTime(operation.depotId, outing.sidingId, origin, true),
    connectionTime(operation.depotId, outing.sidingId, destination, false),
  ]).then(([outbound, inbound]) => {
    if (outing.calculation === calculation) {
      calculation.outbound = outbound;
      calculation.inbound = inbound;
      if (outing.checkLegacyDepotTimes) applyWorkspaceSync(() => {
        if (outing.manualOut === departureTime - Math.round(outbound.legacyMillis / 1000)) outing.manualOut = null;
        const legacyTerminal = outing.legacyTerminal ?? terminalTime;
        if (outing.manualIn === legacyTerminal + Math.round(inbound.legacyMillis / 1000)) outing.manualIn = null;
        delete outing.checkLegacyDepotTimes;
        delete outing.legacyTerminal;
      });
      outing.plannedOut = outing.manualOut ?? departureTime - Math.round(outbound.millis / 1000);
      outing.plannedIn = outing.manualIn ?? terminalTime + Math.round(inbound.millis / 1000);
      if (editor.operations.includes(operation) && operation.outings.includes(outing)) refreshEditorTrains();
    }
    return calculation.status = { ok: true };
  }, error => calculation.status = { ok: false, message: error.message });
  return calculation;
}

let operationConfiguration;

function operationTableEntries(operation, projected) {
  const runs = new Map(editor.runs.map(run => [run.id, run]));
  const entries = projected.filter(entry => entry.event);
  for (const outing of operation.outings) {
    for (const id of chronologicalRunIds(outing.runs, runs)) {
      const run = runs.get(id);
      const visible = projected.find(entry => !entry.event && entry.train.id === id);
      entries.push({ ...visible, train: visible?.train ?? { id, number: run.name }, outing, run,
        fromName: run.route.stops[0].name, toName: run.route.stops.at(-1).name,
        start: run.start, end: runTimes(run).stopTimes.at(-1).arrive });
    }
  }
  return entries.sort((a, b) => a.start - b.start || a.end - b.end);
}

function showOperationRun(entry) {
  if (entry.run && !diagram.trains.some(train => train.id === entry.run.id)) {
    const index = editor.sections.findIndex(section => section.routes.includes(entry.run.route.id));
    if (index < 0) return;
    editor.index = index;
  }
  $('show-graph').click();
  const train = diagram.trains.find(item => item.id === entry.train.id
    && item.startRow === entry.train.startRow && item.endRow === entry.train.endRow)
    ?? diagram.trains.find(item => item.id === entry.train.id);
  if (train) {
    selectTrain(train, true);
    canvas.focus({ preventScroll: true });
  }
}

function openOperationDialog(title, ...content) {
  const dialog = $('operation-action-dialog');
  const close = make('button', '关闭');
  close.onclick = () => dialog.close();
  const heading = make('h2', title);
  heading.id = 'operation-action-title';
  const feedback = make('p', '');
  feedback.dataset.actionError = '';
  feedback.setAttribute('role', 'alert');
  dialog.setAttribute('aria-labelledby', heading.id);
  dialog.replaceChildren(heading, ...content, feedback, close);
  if (!dialog.open) dialog.showModal();
  return dialog;
}

function openAddOperationRun(operation) {
  const assigned = new Set(editor.operations.flatMap(item => item.outings.flatMap(outing => outing.runs)));
  const runs = editor.runs.filter(run => !assigned.has(run.id)).sort((a, b) => a.start - b.start);
  const existing = editorSelect([['', '新建班次'], ...runs.map(run => [run.id, run.name + ' · ' + clock(run.start)])]);
  const route = editorSelect(editor.data.routes.map(item => [item.id, item.name]));
  const time = timeInput('');
  const number = make('input', '');
  number.maxLength = 80;
  const newFields = make('div', '', 'editor-fields');
  newFields.append(editorField('交路', route), editorField('首站发车时刻', time), editorField('车次号', number));
  existing.onchange = () => { newFields.hidden = Boolean(existing.value); };
  const selected = operationConfiguration?.operation === operation ? operationConfiguration.outing : null;
  const outingChoice = editorSelect(operation.outings.map((outing, index) => [index, '出入库安排 ' + (index + 1)])
    .concat([['new', '新建出入库安排']]), selected ? String(operation.outings.indexOf(selected)) : '');
  const fields = make('div', '', 'editor-fields');
  fields.append(editorField('班次', existing), editorField('加入', outingChoice));
  const add = editorButton('添加班次', () => {
    const outing = operation.outings[Number(outingChoice.value)] ?? newOuting();
    if (outing.sharedThrough) throw Error('请先加载完整接续区间，再修改跨线路运用。');
    let run = editor.runs.find(item => item.id === existing.value);
    if (existing.value && (!run || editor.operations.some(item => item.outings.some(outing => outing.runs.includes(run.id))))) {
      throw Error('此班次已被分配或删除。');
    }
    if (!run) {
      const currentRoute = editor.data.routes.find(item => item.id === route.value);
      const name = number.value.trim();
      const error = trainNumberError(name);
      if (!currentRoute) throw Error('请选择交路。');
      requireRoutable(currentRoute);
      if (error) throw Error(error);
      run = { id: newRunId(), name, start: parseEditorTime(time.value), route: currentRoute, original: currentRoute, extra: {} };
      editor.runs.push(run);
    }
    if (!operation.outings.includes(outing)) operation.outings.push(outing);
    outing.runs.push(run.id);
    $('operation-action-dialog').close();
    operationConfiguration = null;
    updateSections();
    const row = operationRows.find(item => item.number === operation.number);
    const entry = row?.entries.find(item => item.train.id === run.id);
    if (entry) selectOperationTrain(row, entry.train);
  }, 'primary');
  openOperationDialog('添加班次', fields, newFields, add);
}

function openOperationOutings(operation) {
  const depot = editor.data.depots.find(item => item.id === operation.depotId) ?? { id: operation.depotId, sidings: [] };
  const panel = make('div', '', 'operation-outing-editor');
  for (const [index, outing] of operation.outings.entries()) {
    panel.append(renderOuting(operation, depot, outing, index));
    if (!outing.runs.length) panel.append(editorButton('删除空安排 ' + (index + 1), () => {
      operation.outings.splice(operation.outings.indexOf(outing), 1);
      renderOperationEditor();
      openOperationOutings(operation);
    }));
  }
  panel.append(editorButton('添加出入库安排', () => {
    operation.outings.push(newOuting());
    renderOperationEditor();
    openOperationOutings(operation);
  }));
  openOperationDialog('出入库安排 · ' + operation.number, panel);
}

async function returnAfterOperationRun(operation, outing, run, tail) {
  if (outing.sharedThrough) throw Error('请先加载完整接续区间，再修改跨线路运用。');
  const next = editor.runs.find(item => item.id === tail[0]);
  if (!outing.sidingId) throw Error('请先在出入库安排中选择侧线。');
  const depot = operation.depotId;
  const siding = outing.sidingId;
  const [inbound, outbound] = await Promise.all([
    connectionTime(depot, siding, run.route.stops.at(-1).platformId, false),
    connectionTime(depot, siding, next.route.stops[0].platformId, true),
  ]);
  const gap = next.start - runTimes(run).stopTimes.at(-1).arrive;
  if (gap < Math.round(inbound.millis / 1000) + Math.round(outbound.millis / 1000)) {
    throw Error('下一班发车前没有足够时间完成回库和再次出库。');
  }
  const runs = new Map(editor.runs.map(item => [item.id, item]));
  const current = chronologicalRunIds(outing.runs, runs);
  if (!current.includes(run.id) || operation.depotId !== depot || outing.sidingId !== siding || !editor.operations.includes(operation)
      || !operation.outings.includes(outing) || JSON.stringify(current.slice(current.indexOf(run.id) + 1)) !== JSON.stringify(tail)) {
    throw Error('出入库安排已变化，请重新操作。');
  }
  const following = { ...newOuting(), sidingId: siding, runs: tail, manualIn: outing.manualIn };
  outing.runs = current.slice(0, current.indexOf(run.id) + 1);
  outing.manualIn = null;
  operation.outings.splice(operation.outings.indexOf(outing) + 1, 0, following);
  renderOperationEditor();
}

function appendOperationRunActions(cell, operation, { outing, run }) {
  if (!outing || !run) return;
  const ordered = chronologicalRunIds(outing.runs, new Map(editor.runs.map(item => [item.id, item])));
  const tail = ordered.slice(ordered.indexOf(run.id) + 1);
  const remove = editorButton('删除', () => {
    if (outing.sharedThrough) throw Error('请先加载完整接续区间，再修改跨线路运用。');
    outing.runs = outing.runs.filter(id => id !== run.id);
    renderOperationEditor();
  });
  remove.title = '从该运用移除此班次';
  const back = tail.length
    ? editorButton('回库', () => returnAfterOperationRun(operation, outing, run, tail))
    : make('button', '已安排回库');
  if (!tail.length) back.disabled = true;
  cell.append(remove, back);
}

function renderOperationEditor() {
  operationConfiguration = null;
  const tools = $('operation-tools');
  const number = make('input', '');
  const formation = make('input', '');
  const depotChoice = editorSelect([['', '选择车厂'], ...editor.data.depots.map(depot => [depot.id, depot.name])]);
  const fields = make('div', '', 'editor-fields');
  fields.append(editorField('运用番号', number), editorField('车厂', depotChoice), editorField('编组号', formation),
    editorButton('创建运用', () => {
      bindOperation(number.value.trim(), depotChoice.value, formation.value.trim());
      operationTrain = null;
      renderOperationEditor();
      $('operation-choice').value = number.value.trim();
      renderOperationDetail();
    }));
  fields.append(editorButton('自动分配列车', openAutoAssignment, 'primary'));
  tools.replaceChildren(make('summary', '运用工具'), fields);
  if (!editor.data.depots.length) tools.append(make('p', '当前维度没有可用于编排出入库的铁路车厂。', 'editor-note'));
  renderEditorGraph();
}

function renderOperationConfiguration(row, train) {
  const container = $('operation-editor');
  if ($('operations-view').hidden) return;
  const operation = row && editor.operations.find(item => item.number === row.number);
  if (!operation) {
    operationConfiguration = null;
    container.replaceChildren();
    return;
  }
  const run = train && editor.runs.find(item => item.id === train.id);
  const outingIndex = run ? operation.outings.findIndex(outing => outing.runs.includes(run.id)) : -1;
  const outing = operation.outings[outingIndex];
  if (operationConfiguration?.operation === operation && operationConfiguration.run === run
      && operationConfiguration.outing === outing) {
    if (run) operationConfiguration.panel.firstElementChild.textContent = train.number + ' · 详细配置';
    return;
  }
  const configuration = { operation, run, outing };
  operationConfiguration = configuration;
  const depots = editor.data.depots;
  const depot = depots.find(item => item.id === operation.depotId)
    ?? { id: operation.depotId, name: '原车辆段已不存在', sidings: [] };
  const panel = make(run ? 'fieldset' : 'details', '');
  configuration.panel = panel;
  if (!run) {
    panel.dataset.operationNumber = operation.number;
    const previous = container.firstElementChild;
    panel.open = previous?.dataset.operationNumber === operation.number && previous.open;
  }
  panel.append(make(run ? 'legend' : 'summary', run ? train.number + ' · 详细配置' : '配置运用 ' + operation.number));
  const depotChoice = editorSelect([...depots.map(item => [item.id, item.name]),
    ...(!depots.includes(depot) ? [[depot.id, depot.name]] : [])], depot.id);
  const fields = make('div', '', 'editor-fields');
  const depotStatus = make('p', '', 'editor-note');
  depotStatus.setAttribute('role', 'status');
  depotChoice.onchange = () => {
    const next = depots.find(item => item.id === depotChoice.value);
    if (!next || next.id === operation.depotId) return;
    if (editor.operations.some(item => item !== operation && item.depotId === next.id && item.formation === operation.formation)) {
      depotChoice.value = operation.depotId;
      depotStatus.textContent = '该车辆段的编组已绑定到另一个运用番号。';
      return;
    }
    operation.depotId = next.id;
    for (const item of operation.outings) {
      if (!next.sidings.some(siding => siding.id === item.sidingId)) item.sidingId = '';
      item.calculation = null;
      item.manualOut = item.manualIn = item.plannedOut = item.plannedIn = null;
    }
    renderOperationEditor();
  };
  fields.append(editorField('车辆段', depotChoice), make('span', '编组 ' + operation.formation, 'editor-note'));
  panel.append(fields, make('p', '车辆段适用于整个运用。侧线号适用于同一出入库安排中的全部车次。', 'editor-note'), depotStatus);
  const shared = make('div', '', 'editor-note');
  shared.hidden = true;
  panel.append(shared);
  if (outing) {
    const siding = makeOutingSiding(operation, depot, outing, renderOperationEditor);
    fields.append(editorField('侧线号', siding));
  } else if (!run) {
    panel.append(editorButton('删除运用', () => {
      editor.operations.splice(editor.operations.indexOf(operation), 1);
      renderOperationEditor();
    }));
  }
  if (run) {
    const runPanel = make('details', '');
    runPanel.append(make('summary', '车次、站台及停站配置'));
    showRunEditor(runPanel, train, false);
    panel.append(runPanel);
  }
  container.replaceChildren(panel);

  api('shared-trips').then(trips => {
    if (operationConfiguration !== configuration) return;
    const loaded = new Set(editor.runs.map(run => run.id));
    const imported = new Set([...sharedTripIds.values()].flatMap(ids => [...ids]));
    trips.sort((a, b) => a.startSeconds - b.startSeconds || a.line.localeCompare(b.line) || a.tripId.localeCompare(b.tripId));
    const reference = trips.find(trip => trip.depotId === operation.depotId && trip.formation === operation.formation
      && !loaded.has(trip.tripId) && !imported.has(trip.tripId));
    if (!reference) return;
    shared.hidden = false;
    shared.append(editorButton('共享车次 ' + reference.number + ' · ' + reference.line + ' · ' + clock(reference.startSeconds),
      () => addSharedSection(reference)));
  }).catch(error => {
    if (operationConfiguration === configuration) message.textContent = '读取共享车次失败：' + error.message;
  });
}

function makeOutingSiding(operation, depot, outing, refresh) {
  const reservations = sidingReservations(editor.operations);
  const siding = editorSelect([['', '选择侧线'], ...depot.sidings.map(item => {
    const used = reservations.get(JSON.stringify([depot.id, item.id])) ?? 0;
    return [item.id, sidingOptionLabel(item, used)];
  })], outing.sidingId);
  siding.onchange = () => {
    outing.sidingId = siding.value;
    outing.manualOut = outing.manualIn = null;
    refresh();
  };
  return siding;
}

function renderOuting(operation, depot, outing, index) {
  const panel = make('fieldset', '');
  const runs = new Map(editor.runs.map(run => [run.id, run]));
  const ordered = chronologicalRunIds(outing.runs, runs);
  const endpoints = [...new Set([ordered[0], ordered.at(-1)])].filter(Boolean);
  const service = endpoints.length ? ' · ' + endpoints.map(id => runs.get(id).name).join(' → ') : '';
  panel.append(make('legend', '出入库安排 ' + (index + 1) + service));
  const refresh = () => {
    renderOperationEditor();
    openOperationOutings(operation);
  };
  const siding = makeOutingSiding(operation, depot, outing, refresh);
  const fields = make('div', '', 'editor-fields');
  const out = timeInput('');
  const back = timeInput('');
  const summary = make('div', '', 'editor-fields editor-note');
  const status = make('span', '');
  status.setAttribute('role', 'status');
  const update = editorButton('更新出入库安排', () => {
    const departure = parseOutingTime(out.value);
    const arrival = parseOutingTime(back.value);
    outing.manualOut = outing.plannedOut = departure;
    outing.manualIn = outing.plannedIn = arrival;
    if (departure == null || arrival == null) outing.calculation = null;
    refresh();
  });
  const departureNumber = make('input', '');
  departureNumber.value = outing.departureNumber ?? '';
  departureNumber.maxLength = 80;
  departureNumber.placeholder = '例如 回101';
  departureNumber.oninput = () => {
    const number = departureNumber.value.trim();
    if (number === (outing.departureNumber ?? '')) {
      departureNumber.setCustomValidity('');
      return;
    }
    const error = number ? trainNumberError(number) : '';
    departureNumber.setCustomValidity(error);
    if (error) {
      departureNumber.reportValidity();
      return;
    }
    outing.departureNumber = number;
    refreshEditorTrains();
  };
  const retry = editorButton('重新计算', () => fillTimes(true));
  retry.hidden = true;
  const refreshSiding = editorButton('刷新侧线耗时', async () => {
    editor.data.depots = await api('depots');
    connectionTimes.clear();
    transferPaths.clear();
    for (const item of editor.operations.flatMap(item => item.outings)) {
      item.calculation = null;
      item.transfers = null;
    }
    refresh();
  });
  refreshSiding.disabled = !outing.sidingId;
  summary.append(status, retry, refreshSiding);
  fields.append(editorField('侧线号', siding), editorField('计划出库时刻', out),
    editorField('计划回库时刻', back), editorField('出库回送车次号', departureNumber), update);
  panel.append(fields, summary);

  async function fillTimes(force = false) {
    if (force) outing.manualOut = outing.manualIn = null;
    const calculation = calculateOuting(operation, outing, force);
    if (force) refreshEditorTrains();
    retry.hidden = true;
    const apply = () => {
      out.value = outing.plannedOut == null ? '' : operationClock(outing.plannedOut);
      back.value = outing.plannedIn == null ? '' : operationClock(outing.plannedIn);
    };
    apply();
    out.disabled = back.disabled = update.disabled = Boolean(calculation);
    if (!calculation) {
      status.textContent = '选择侧线并加入班次后自动填写出入库时刻。';
      return;
    }
    status.textContent = '正在计算出入库时刻…';
    const result = await calculation.result;
    if (!panel.isConnected || outing.calculation !== calculation) return;
    out.disabled = back.disabled = update.disabled = false;
    status.textContent = result.ok ? '' : result.message;
    retry.hidden = result.ok;
    apply();
  }

  const transferStatus = make('p', '', 'editor-note');
  transferStatus.setAttribute('role', 'status');
  panel.append(transferStatus);
  function showTransferStatus(transfers) {
    transfers.result.then(() => {
      if (!panel.isConnected || outing.transfers !== transfers) return;
      const byId = new Map(editor.runs.map(run => [run.id, run]));
      const notes = transfers.errors.map(item => byId.get(item.beforeId).name + ' → '
        + byId.get(item.afterId).name + ' · ' + item.error);
      for (const transfer of transfers.paths) {
        const before = byId.get(transfer.beforeId);
        const after = byId.get(transfer.afterId);
        const available = after.start - runTimes(before).stopTimes.at(-1).arrive;
        const required = Math.ceil(transfer.millis / 1000);
        if (available < required) notes.push(before.name + ' → ' + after.name + ' · 两端停站与回送预计需要 '
          + required + ' 秒，下一班可能晚发');
      }
      transferStatus.textContent = notes.join(' · ');
      retryTransfers.hidden = !transfers.errors.length;
    });
  }
  const retryTransfers = editorButton('重新查找回送路径', () =>
    showTransferStatus(calculateTransfers(outing, chronologicalRunIds(outing.runs, runs), runs, true)));
  retryTransfers.hidden = true;
  panel.append(retryTransfers);
  fillTimes();
  showTransferStatus(outing.transfers);
  return panel;
}

function parseOutingTime(value) {
  const text = value.trim();
  if (!text) return null;
  if (text.startsWith('前一日 ')) return parseEditorTime(text.slice(4)) - 86400;
  return parseEditorTime(text);
}

function operationClock(seconds) {
  return seconds < 0 ? '前一日 ' + clock(((seconds % 86400) + 86400) % 86400) : clock(seconds);
}
