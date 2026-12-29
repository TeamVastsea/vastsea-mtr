'use strict';

function minimumVehicleDuties(runs, turnaround) {
  const ordered = [...runs].sort((a, b) => a.start - b.start);
  const arrivals = new Map();
  ordered.forEach((run, index) => {
    const station = run.route.stops.at(-1).stationId;
    if (!arrivals.has(station)) arrivals.set(station, { pending: [], ready: [], cursor: 0 });
    const minimum = run.useMotionTiming ? minimumTerminalDwellSeconds : 0;
    const available = runTimes(run).stopTimes.at(-1).arrive + Math.max(turnaround, minimum);
    arrivals.get(station).pending.push({ index, available });
  });
  for (const { pending } of arrivals.values()) {
    pending.sort((a, b) => a.available - b.available || a.index - b.index);
  }

  // At each station, using an available vehicle now cannot reduce the number of
  // later departures it can cover. Each arriving vehicle can be reused once.
  const duties = [];
  const dutyByArrival = [];
  ordered.forEach((run, index) => {
    const station = arrivals.get(run.route.stops[0].stationId);
    while (station && station.cursor < station.pending.length) {
      const arrival = station.pending[station.cursor];
      if (arrival.available > run.start || arrival.index >= index) break;
      station.ready.push(arrival.index);
      station.cursor++;
    }
    const previous = station?.ready.pop();
    const duty = previous == null ? [] : dutyByArrival[previous];
    if (previous == null) duties.push(duty);
    duty.push(run);
    dutyByArrival[index] = duty;
  });
  return duties;
}

function automaticConnectionTimes(sidingId, turnaround) {
  const transfers = new Map();
  return (from, to) => {
    if (from.platformId === to.platformId) return Promise.resolve(Math.max(turnaround, minimumTerminalDwellSeconds));
    const key = JSON.stringify([from.platformId, to.platformId]);
    if (!transfers.has(key)) {
      transfers.set(key, transferPath(from.platformId, to.platformId, sidingId)
        .then(path => Math.max(turnaround, path.millis / 1000)));
    }
    return transfers.get(key);
  };
}

async function sidingVehicleDuties(runs, siding, turnaround) {
  const ordered = [...runs].sort((a, b) => a.start - b.start);
  const motion = sidingMotion(siding);
  const required = automaticConnectionTimes(siding.id, turnaround);
  const times = new Map();
  for (const run of ordered) {
    const origin = run.route.stops[0];
    const terminal = run.route.stops.at(-1);
    if (!times.has(origin.stationId)) times.set(origin.stationId, { origins: new Map(), terminals: new Map() });
    if (!times.has(terminal.stationId)) times.set(terminal.stationId, { origins: new Map(), terminals: new Map() });
    times.get(origin.stationId).origins.set(origin.platformId, origin);
    times.get(terminal.stationId).terminals.set(terminal.platformId, terminal);
  }
  const gaps = new Map();
  await Promise.all([...times.values()].flatMap(({ origins, terminals }) =>
    [...terminals.values()].flatMap(from => [...origins.values()].map(to =>
      required(from, to).then(seconds => gaps.set(JSON.stringify([from.platformId, to.platformId]), seconds),
        () => gaps.set(JSON.stringify([from.platformId, to.platformId]), Infinity))))));
  const arrivals = ordered.map(run => runTimes(run, false, motion).stopTimes.at(-1).arrive);
  const predecessors = ordered.map((run, index) => {
    const to = run.route.stops[0];
    const candidates = [];
    for (let prior = index - 1; prior >= 0; prior--) {
      const from = ordered[prior].route.stops.at(-1);
      if (from.stationId === to.stationId
          && arrivals[prior] + gaps.get(JSON.stringify([from.platformId, to.platformId])) <= run.start) {
        candidates.push(prior);
      }
    }
    return candidates;
  });

  // A maximum matching on earlier arrivals and later departures yields a minimum path cover.
  const successor = new Array(ordered.length).fill(-1);
  const predecessor = new Array(ordered.length).fill(-1);
  function match(departure, seen) {
    for (const arrival of predecessors[departure]) {
      if (seen.has(arrival)) continue;
      seen.add(arrival);
      if (successor[arrival] === -1 || match(successor[arrival], seen)) {
        successor[arrival] = departure;
        predecessor[departure] = arrival;
        return true;
      }
    }
    return false;
  }
  ordered.forEach((_, index) => match(index, new Set()));
  return ordered.flatMap((_, index) => {
    if (predecessor[index] !== -1) return [];
    const duty = [];
    for (let next = index; next !== -1; next = successor[next]) duty.push(ordered[next]);
    return [duty];
  });
}

function sidingCapacity(siding) {
  if (!siding?.cars) return 0;
  return siding.vehicleLimit === -1 ? Infinity : Math.max(0, siding.vehicleLimit || 0);
}

async function splitAutomaticOutings({ duty, depotId, sidingId, motion }) {
  const connect = (run, outbound) => connectionTime(depotId, sidingId,
    (outbound ? run.route.stops[0] : run.route.stops.at(-1)).platformId, outbound);
  const groups = [[duty[0].id]];
  await Promise.all([connect(duty[0], true), connect(duty.at(-1), false)]);
  for (let index = 1; index < duty.length; index++) {
    const previous = duty[index - 1];
    const next = duty[index];
    const gap = next.start - runTimes(previous, false, motion).stopTimes.at(-1).arrive;
    if (gap <= 1800) {
      groups.at(-1).push(next.id);
      continue;
    }
    const paths = await Promise.allSettled([connect(previous, false), connect(next, true)]);
    if (paths.every(path => path.status === 'fulfilled')) {
      const roundTrip = paths.reduce((seconds, path) => seconds + path.value.millis / 1000, 0);
      if (gap > Math.max(roundTrip * 3, roundTrip + 1800)) groups.push([]);
    }
    groups.at(-1).push(next.id);
  }
  return groups.map(runs => ({ ...newOuting(), sidingId, runs }));
}

async function checkAutomaticConnections({ duty, outings, sidingId, motion }, turnaround) {
  const byId = new Map(duty.map(run => [run.id, run]));
  const requiredTime = automaticConnectionTimes(sidingId, turnaround);
  for (const outing of outings) {
    for (let index = 1; index < outing.runs.length; index++) {
      const before = byId.get(outing.runs[index - 1]);
      const after = byId.get(outing.runs[index]);
      const from = before.route.stops.at(-1);
      const to = after.route.stops[0];
      const arrival = runTimes(before, false, motion).stopTimes.at(-1).arrive;
      const required = await requiredTime(from, to);
      const shortfall = Math.ceil(arrival + required - after.start);
      if (shortfall > 0) {
        throw Error(before.name + ' → ' + after.name + ' 按所选侧线计算还差 ' + shortfall + ' 秒才能接续。');
      }
    }
  }
}

function sidingOptionLabel(siding, reserved = 0) {
  const name = siding.name || siding.id;
  if (!siding.cars) return name + ' · 未配置车辆';
  const capacity = sidingCapacity(siding);
  if (capacity === Infinity) return name + ' · 出车不限';
  if (!capacity) return name + ' · 不可自动出车';
  return name + ' · 已分配 ' + reserved + '/' + capacity + ' 列';
}

function sidingReservations(operations) {
  const reservations = new Map();
  for (const operation of operations) {
    const sidings = new Set(operation.outings.map(outing => outing.sidingId).filter(Boolean));
    for (const sidingId of sidings) {
      const key = JSON.stringify([operation.depotId, sidingId]);
      reservations.set(key, (reservations.get(key) ?? 0) + 1);
    }
  }
  return reservations;
}

function checkAutoAssignments(assignments, depots, operations) {
  const names = new Set(operations.map(operation => operation.number));
  const formations = new Set(operations.map(operation => JSON.stringify([operation.depotId, operation.formation])));
  const reservations = sidingReservations(operations);
  for (const { number, formation, depotId, sidingId } of assignments) {
    const depot = depots.find(item => item.id === depotId);
    const siding = depot?.sidings.find(item => item.id === sidingId);
    if (!number || !formation || !siding) throw Error('请为每个运用填写番号和编组号，并选择车厂、侧线。');
    if (names.has(number)) throw Error('运用番号「' + number + '」已存在。');
    const formationKey = JSON.stringify([depotId, formation]);
    if (formations.has(formationKey)) throw Error(depot.name + ' 的编组「' + formation + '」已绑定其他运用。');
    const capacity = sidingCapacity(siding);
    if (!capacity) throw Error(depot.name + ' 的侧线「' + siding.name + '」没有可用的自动出车名额。');
    const key = JSON.stringify([depotId, sidingId]);
    const count = (reservations.get(key) ?? 0) + 1;
    if (count > capacity) {
      throw Error(depot.name + ' 的侧线「' + siding.name + '」超出出车上限 ' + capacity + ' 列。');
    }
    reservations.set(key, count);
    names.add(number);
    formations.add(formationKey);
  }
}

function openAutoAssignment() {
  const dialog = $('auto-assign-dialog');
  const form = $('auto-assign-form');
  const routes = $('auto-assign-routes');
  const rows = $('auto-assign-results');
  const status = $('auto-assign-status');
  const commit = $('auto-assign-commit');
  const preview = $('auto-assign-preview');
  const turnaround = $('auto-assign-turnaround');
  const previewSiding = $('auto-assign-preview-siding');
  const choices = editor.data.depots.flatMap(depot => depot.sidings.filter(siding => sidingCapacity(siding) > 0)
    .map(siding => ({ depot, siding })));
  previewSiding.replaceChildren(...editorSelect([['', '未指定（粗估）'], ...choices.map(({ depot, siding }) =>
    [siding.id, depot.name + ' · ' + sidingOptionLabel(siding)])]).options);
  previewSiding.value = choices.length === 1 ? choices[0].siding.id : '';
  const occupied = new Set(editor.operations.flatMap(operation => operation.outings.flatMap(outing => outing.runs)));
  const eligible = editor.runs.filter(run => !occupied.has(run.id));
  const options = editor.data.routes.flatMap(route => {
    const count = eligible.filter(run => run.route.id === route.id).length;
    if (!count) return [];
    const input = make('input', '');
    input.type = 'checkbox';
    input.checked = true;
    input.value = route.id;
    const label = make('label', '', 'auto-assign-choice');
    label.append(input, document.createTextNode(route.name + ' · ' + count + ' 班'));
    return [{ input, label }];
  });
  routes.replaceChildren(make('legend', '参与分配的交路'), ...options.map(option => option.label));
  rows.replaceChildren();
  commit.disabled = true;
  preview.disabled = !options.length;
  status.textContent = options.length ? '' : '当前没有可分配的班次。';
  let draft;
  let revision = 0;

  const invalidate = () => {
    revision++;
    draft = undefined;
    rows.replaceChildren();
    commit.disabled = true;
    status.textContent = '';
  };
  routes.onchange = turnaround.oninput = previewSiding.onchange = invalidate;
  $('cancel-auto-assign').onclick = () => dialog.close();

  async function loadPreview() {
    invalidate();
    const selected = new Set(options.filter(option => option.input.checked).map(option => option.input.value));
    const runs = eligible.filter(run => selected.has(run.route.id));
    if (!runs.length || !turnaround.reportValidity()) {
      if (!runs.length) status.textContent = '请至少选择一条交路。';
      return;
    }
    const requested = revision;
    const chosen = choices.find(item => item.siding.id === previewSiding.value);
    preview.disabled = true;
    status.textContent = '正在计算接续和侧线容量…';
    try {
      const depots = await api('depots');
      const yard = depots.find(depot => depot.id === chosen?.depot.id);
      const sidingForPreview = yard?.sidings.find(siding => siding.id === chosen.siding.id);
      if (chosen && !sidingCapacity(sidingForPreview)) throw Error('用于预览的侧线已不可用。');
      const duties = sidingForPreview ? await sidingVehicleDuties(runs, sidingForPreview, turnaround.valueAsNumber)
        : minimumVehicleDuties(runs, turnaround.valueAsNumber);
      if (!dialog.open || requested !== revision || preview.onclick !== loadPreview) return;
      const names = new Set(editor.operations.map(operation => operation.number));
      let next = 1;
      draft = duties.map(duty => {
        let number;
        do {
          number = 'U' + String(next++).padStart(2, '0');
        } while (names.has(number));
        const row = make('fieldset', '');
        row.append(make('legend', duty.map(run => run.name).join(' → ')));
        const name = make('input', '');
        name.value = number;
        name.required = true;
        const formation = make('input', '');
        formation.required = true;
        const depot = editorSelect([['', '选择车厂'], ...depots.map(item => [item.id, item.name])]);
        const siding = editorSelect([['', '选择侧线']]);
        function showSidings() {
          const yard = depots.find(item => item.id === depot.value);
          const choices = yard?.sidings.filter(item => sidingCapacity(item) > 0) ?? [];
          const reservations = sidingReservations(editor.operations);
          siding.replaceChildren(...editorSelect([['', '选择侧线'], ...choices.map(item => {
            const used = reservations.get(JSON.stringify([yard.id, item.id])) ?? 0;
            return [item.id, sidingOptionLabel(item, used)];
          })]).options);
        }
        depot.onchange = showSidings;
        if (yard || depots.length === 1) {
          depot.value = yard?.id ?? depots[0].id;
          showSidings();
          if (sidingForPreview) siding.value = sidingForPreview.id;
        }
        const fields = make('div', '', 'editor-fields');
        fields.append(editorField('运用番号', name), editorField('编组号', formation),
          editorField('车厂', depot), editorField('侧线', siding));
        row.append(fields);
        rows.append(row);
        return { duty, name, formation, depot, siding };
      });
      status.textContent = runs.length + ' 班 · ' + (sidingForPreview ? '按所选侧线接续至少需 ' : '粗估至少需 ')
        + duties.length + ' 列车' + (sidingForPreview ? '' : '（未计换站台回送）');
      commit.disabled = false;
    } catch (error) {
      if (preview.onclick === loadPreview && requested === revision) status.textContent = error.message;
    } finally {
      if (preview.onclick === loadPreview) preview.disabled = false;
    }
  }
  preview.onclick = loadPreview;

  form.onsubmit = async function createOperations(event) {
    event.preventDefault();
    if (!draft || commit.disabled) return;
    const assignments = draft.map(({ duty, name, formation, depot, siding }) => ({
      duty, number: name.value.trim(), formation: formation.value.trim(),
      depotId: depot.value, sidingId: siding.value,
    }));
    const fields = [...form.querySelectorAll('input, select')];
    fields.forEach(field => { field.disabled = true; });
    commit.disabled = preview.disabled = true;
    status.textContent = '正在检查侧线容量和出入库路径…';
    try {
      const depots = await api('depots');
      checkAutoAssignments(assignments, depots, editor.operations);
      for (const item of assignments) {
        if (!dialog.open || form.onsubmit !== createOperations) return;
        try {
          item.motion = sidingMotion(depots.find(depot => depot.id === item.depotId).sidings
            .find(siding => siding.id === item.sidingId));
          item.outings = await splitAutomaticOutings(item);
          await checkAutomaticConnections(item, turnaround.valueAsNumber);
        } catch (error) {
          throw Error(item.number + ' · ' + error.message);
        }
      }
      if (!dialog.open || form.onsubmit !== createOperations) return;
      const latest = await api('depots');
      if (!dialog.open || form.onsubmit !== createOperations) return;
      checkAutoAssignments(assignments, latest, editor.operations);
      for (const item of assignments) {
        const current = sidingMotion(latest.find(depot => depot.id === item.depotId).sidings.find(siding => siding.id === item.sidingId));
        if (JSON.stringify(current) !== JSON.stringify(item.motion)) {
          connectionTimes.clear();
          transferPaths.clear();
          throw Error('侧线参数已更新，请重新确认分配。');
        }
      }
      editor.data.depots = latest;
      editor.operations.push(...assignments.map(({ number, formation, depotId, outings }) => ({
        number, formation, depotId, outings,
      })));
      dialog.close();
      renderOperationEditor();
    } catch (error) {
      if (form.onsubmit === createOperations) status.textContent = error.message;
    } finally {
      fields.forEach(field => { field.disabled = false; });
      if (form.onsubmit === createOperations) commit.disabled = preview.disabled = false;
    }
  };
  dialog.showModal();
}
