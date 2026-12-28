'use strict';

const occupancy = { start: null, span: 7200, end: DAY, selected: null, selectedRuns: new Set(), drag: null, applying: false };
const occupancyFeedback = $('occupancy-feedback');
const occupancyStation = $('occupancy-station');

function occupancyRange(start, span, end, factor = 1, anchor = 0.5) {
  const nextSpan = Math.max(300, Math.min(end, span * factor));
  const nextStart = Math.max(0, Math.min(end - nextSpan, start + (span - nextSpan) * anchor));
  return { start: nextStart, span: nextSpan };
}

function selectOccupancyRuns(ids, additive = false) {
  if (!additive) occupancy.selectedRuns.clear();
  for (const id of ids) {
    if (additive && occupancy.selectedRuns.has(id)) occupancy.selectedRuns.delete(id);
    else occupancy.selectedRuns.add(id);
  }
}

function terminalOccupancySeconds(stop) {
  return Math.max(minimumTerminalDwellSeconds, (stop.dwellMillis ?? 0) / 1000);
}

function occupancyConnections(runs, operations, timings) {
  const connections = [];
  for (const operation of operations) {
    for (const outing of operation.outings) {
      const ids = chronologicalRunIds(outing.runs.filter(id => runs.has(id)), runs);
      for (let index = 1; index < ids.length; index++) {
        const before = runs.get(ids[index - 1]);
        const after = runs.get(ids[index]);
        const from = before.route.stops.at(-1);
        const to = after.route.stops[0];
        if (!from.platformId || !to.platformId) continue;
        const arrival = timings.get(before.id).stopTimes.at(-1).arrive;
        const next = timings.get(after.id);
        const plannedDeparture = next.stopTimes[0].depart;
        if (arrival == null || plannedDeparture == null) continue;
        const samePlatform = from.platformId === to.platformId;
        const transfer = samePlatform ? null : outing.transfers?.paths.find(path => path.beforeId === before.id
          && path.afterId === after.id && path.fromPlatformId === from.platformId && path.toPlatformId === to.platformId);
        if (!samePlatform && !transfer) continue;
        const destinationDwell = terminalOccupancySeconds(to);
        const required = transfer ? transfer.millis / 1000 : minimumTerminalDwellSeconds;
        const departure = Math.max(plannedDeparture, arrival + required);
        const delay = departure - plannedDeparture;
        if (delay > 0) {
          const shift = time => time == null ? time : time + delay;
          next.stopTimes = next.stopTimes.map(({ arrive, depart }) => ({ arrive: shift(arrive), depart: shift(depart) }));
          next.legStarts = next.legStarts.map(shift);
        }
        connections.push({ before, after, outing, samePlatform,
          platformArrival: transfer ? arrival + required - destinationDwell : arrival,
          platformRelease: transfer ? arrival + transfer.originDwellMillis / 1000 : departure });
      }
    }
  }
  return connections;
}

function platformOccupancies(runs, operations) {
  const entries = [];
  const endpoints = new Map();
  const timings = new Map(runs.map(run => [run.id, runTimes(run)]));
  const connections = occupancyConnections(new Map(runs.map(run => [run.id, run])), operations, timings);
  for (const run of runs) {
    const { stopTimes, legStarts } = timings.get(run.id);
    for (const visit of stationVisits(run.route, stopTimes, legStarts)) {
      if ((visit.arrive ?? visit.depart) == null) continue;
      const terminalDwell = terminalOccupancySeconds(visit);
      const start = visit.enter ?? visit.arrive ?? visit.depart - terminalDwell;
      const end = visit.exit ?? visit.depart ?? visit.arrive + terminalDwell;
      const entry = { run, visit, start, end: end > start ? end : start + 1 };
      entries.push(entry);
      if (visit.kind === 'Stop' && (visit.arrive == null || visit.depart == null)) {
        endpoints.set(JSON.stringify([run.id, visit.arrive == null]), entry);
      }
    }
  }
  for (const turn of connections) {
    const before = endpoints.get(JSON.stringify([turn.before.id, false]));
    const after = endpoints.get(JSON.stringify([turn.after.id, true]));
    if (!before || !after) continue;
    if (!turn.samePlatform) {
      before.end = turn.platformRelease;
      after.start = turn.platformArrival;
      continue;
    }
    const connection = { before, after, outing: turn.outing };
    before.connection = after.connection = connection;
    before.end = Math.min(before.end, after.end);
    after.start = before.end;
  }
  return entries.filter(entry => entry.end > entry.start).sort((a, b) => a.start - b.start);
}

function orderedOccupancyStations(routes, sections) {
  const stations = new Map();
  for (const { rows } of sections) {
    for (const row of rows) {
      if (row.id && !stations.has(row.id)) stations.set(row.id, row);
    }
  }
  const corridors = routes.filter(route => !route.error).map(route => [...new Set(
    stationVisits(route).map(visit => visit.stationId).filter(id => stations.has(id)),
  )]).sort((a, b) => b.length - a.length);
  // Start with the longest corridor and preserve its direction when adding shared sections.
  const order = [...(corridors[0] ?? [])];
  for (const corridor of [...corridors.slice(1), ...sections.map(section => section.rows.map(row => row.id))]) {
    const shared = corridor.filter(id => order.includes(id));
    const aligned = order.indexOf(shared[0]) > order.indexOf(shared.at(-1)) ? [...corridor].reverse() : corridor;
    let pending = [];
    let previous;
    for (const id of aligned) {
      if (!stations.has(id)) continue;
      const anchor = order.indexOf(id);
      if (anchor < 0) {
        if (!pending.includes(id)) pending.push(id);
        continue;
      }
      if (pending.length) {
        const insert = previous != null || anchor === 0 ? anchor : order.length;
        order.splice(insert, 0, ...pending);
        pending = [];
      }
      previous = id;
    }
    order.push(...pending);
  }
  return order.map(id => stations.get(id));
}

function occupancyConflicts(entries) {
  const active = new Map();
  const conflicts = [];
  for (const entry of entries) {
    const id = entry.visit.platformId;
    if (!id) continue;
    const overlaps = (active.get(id) ?? []).filter(previous => previous.end > entry.start);
    for (const previous of overlaps) {
      if (previous.run === entry.run) continue;
      const start = entry.start, end = Math.min(entry.end, previous.end);
      if (start < end) conflicts.push({ first: previous, second: entry, start, end });
    }
    overlaps.push(entry);
    active.set(id, overlaps);
  }
  return conflicts;
}

function occupancyKey(entry) {
  const visit = entry.visit;
  return JSON.stringify([entry.run.id, visit.stationId, visit.kind, visit.stopIndex, visit.legIndex, visit.millis, visit.platformId]);
}

function occupancyProposal(entry, platformId) {
  const { run, visit } = entry;
  const platforms = run.route.stops.map(stop => stop.platformId);
  const passPlatforms = { ...run.route.passPlatforms };
  if (visit.kind === 'Stop') {
    platforms[visit.stopIndex] = platformId;
  } else {
    const { legIndex, waypointIndex } = visit;
    const waypoints = [...(passPlatforms[legIndex] ?? [])];
    const offset = waypointIndex ?? run.route.legs[legIndex].passes.filter(pass =>
      pass.waypointIndex != null && pass.millis < visit.millis).length;
    waypoints.splice(offset, Number(waypointIndex != null), platformId);
    passPlatforms[legIndex] = waypoints;
  }
  return routeWithPlatforms(run.route.id, platforms, passPlatforms);
}

async function occupancyChoice(entry, platformId) {
  const route = await occupancyProposal(entry, platformId);
  const connection = entry.connection;
  if (!connection) return { routes: [[entry.run, route]] };

  const { before, after, outing } = connection;
  const partner = entry === before ? after : before;
  function checkTurnaround(requiredMillis, beforeRoute) {
    const run = before.run;
    const arrival = beforeRoute === run.route ? runTimes(run).stopTimes.at(-1).arrive
      : runTimes({ ...run, route: beforeRoute, savedTiming: undefined }, false, assignedRunMotion.get(run)).stopTimes.at(-1).arrive;
    if (arrival + requiredMillis / 1000 > after.run.start) throw Error('两程之间没有足够的折返时间。');
  }
  try {
    const from = entry === before ? platformId : before.visit.platformId;
    const to = entry === after ? platformId : after.visit.platformId;
    const transfer = await transferPath(from, to, outing.sidingId || '');
    checkTurnaround(transfer.millis, entry === before ? route : before.run.route);
    return { routes: [[entry.run, route]] };
  } catch (soloError) {
    if (unavailableRuns.has(partner.run.id) || !partner.visit.platforms.some(platform => platform.id === platformId)) {
      throw soloError;
    }
    const partnerRoute = await occupancyProposal(partner, platformId);
    checkTurnaround(minimumTerminalDwellSeconds * 1000, entry === before ? route : partnerRoute);
    return { routes: [[entry.run, route], [partner.run, partnerRoute]] };
  }
}

function selectOccupancyEntry(entry, additive = false) {
  if (occupancy.applying) return null;
  selectOccupancyRuns([entry.run.id], additive);
  const snapshots = (entry.connection ? [entry.connection.before.run, entry.connection.after.run] : [entry.run])
    .map(run => ({ run, route: run.route, start: run.start, extra: run.extra, savedTiming: run.savedTiming }));
  const siding = entry.connection?.outing.sidingId;
  const choices = new Map();
  const selection = { key: occupancyKey(entry), entry, snapshots, siding, choices };
  occupancy.selected = selection;
  drawOccupancyDiagram();
  occupancyFeedback.textContent = '';
  const canReassign = !unavailableRuns.has(entry.run.id);
  for (const platform of canReassign ? entry.visit.platforms : []) {
    if (platform.id === entry.visit.platformId) continue;
    const choice = { platform };
    choice.label = occupancyPlatformLabel(platform, entry.visit.platforms);
    choices.set(platform.id, choice);
    choice.result = occupancyChoice(entry, platform.id).then(({ routes }) => {
      choice.routes = routes;
    }).catch(error => {
      choice.error = error.message;
    }).finally(() => {
      if (occupancy.selected === selection) renderOccupancyTargets();
    });
  }
  renderOccupancyTargets();
  return selection;
}

function occupancyPlatformLabel(platform, tracks) {
  return tracks.some(track => track.id !== platform.id && track.name === platform.name)
    ? platform.name + ' · ' + platform.id.slice(-4) : platform.name;
}

function renderOccupancyTargets() {
  const selection = occupancy.selected;
  for (const lane of $('occupancy-timeline').querySelectorAll('[data-platform]')) {
    const choice = occupancyLaneChoice(selection, lane);
    lane.dataset.target = choice?.routes ? choice.routes.length === 2 ? 'paired' : 'single'
      : choice && !choice.error ? 'pending' : 'false';
  }
  for (const block of $('occupancy-timeline').querySelectorAll('[data-entry]')) {
    block.setAttribute('aria-pressed', String(block.dataset.entry === selection?.key));
    block.dataset.runSelected = String(occupancy.selectedRuns.has(block.dataset.run));
  }
  const panel = $('occupancy-editor');
  panel.replaceChildren();
  if (!selection || $('occupancy-view').hidden) return;
  const { entry, choices } = selection;
  const cancel = make('button', '取消选择');
  cancel.onclick = () => {
    occupancy.selected = null;
    occupancy.selectedRuns.clear();
    renderOccupancyTargets();
    drawOccupancyDiagram();
  };
  const available = [...choices.values()].filter(choice => choice.routes);
  const pending = [...choices.values()].some(choice => !choice.routes && !choice.error);
  const kind = entry.visit.kind === 'Pass' ? '通过' : '停站';
  panel.append(make('strong', entry.run.name + ' · ' + entry.visit.name + ' · ' + kind));
  if (available.length) {
    const picker = editorSelect(available.map(({ platform, label, routes }) =>
      [platform.id, routes.length === 2 ? label + '（两程一起更换）' : label]), panel.dataset.platform);
    if (!picker.value) picker.selectedIndex = 0;
    picker.onchange = () => { panel.dataset.platform = picker.value; };
    const apply = make('button', '更换站台', 'primary');
    apply.onclick = () => changeOccupancyPlatform(selection, picker.value);
    panel.append(editorField('可达站台', picker), apply);
  }
  if (pending) panel.append(make('span', '正在检查可达站台…'));
  if (!pending && !available.length) panel.append(make('span', '没有其他可达站台。'));
  panel.append(cancel);
}

async function changeOccupancyPlatform(selection, platformId) {
  if (occupancy.applying || occupancy.selected !== selection) return;
  const choice = selection.choices.get(platformId);
  if (!choice) return;
  occupancy.applying = true;
  occupancyFeedback.textContent = '正在核对站台路径…';
  try {
    await choice.result;
    if (!choice.routes) throw Error(choice.error);
    const { run, visit } = selection.entry;
    const staleRun = selection.snapshots.some(({ run, route, start, extra, savedTiming }) =>
      !editor.runs.includes(run) || run.route !== route || run.start !== start || run.extra !== extra || run.savedTiming !== savedTiming);
    const connection = selection.entry.connection;
    let staleConnection = false;
    if (connection) {
      const ids = connection.outing.runs;
      const before = connection.before.run.id, after = connection.after.run.id;
      const runs = new Map(editor.runs.map(item => [item.id, item]));
      const ordered = chronologicalRunIds(ids.filter(id => runs.has(id)), runs);
      staleConnection = !editor.operations.some(operation => operation.outings.includes(connection.outing))
        || connection.outing.sidingId !== selection.siding
        || !ordered.includes(before) || ordered[ordered.indexOf(before) + 1] !== after;
    }
    if (staleRun || staleConnection || workspaceStale || refreshingWorkspace || occupancy.selected !== selection
        || choice.routes.some(([train]) => unavailableRuns.has(train.id))) {
      throw Error('班次或路网已更新，请重新选择。');
    }
    const oldEnd = runTimes(run).stopTimes.at(-1).arrive;
    for (const [train, route] of choice.routes) {
      train.route = route;
      delete train.savedTiming;
    }
    const delta = runTimes(run).stopTimes.at(-1).arrive - oldEnd;
    occupancy.selected = null;
    updateSections();
    const action = visit.kind === 'Pass' ? '改为通过 ' : '改停 ';
    occupancyFeedback.textContent = choice.routes.length === 2
      ? connection.before.run.name + ' → ' + connection.after.run.name + ' 在 ' + visit.name + ' 一起改停 ' + choice.label + '。'
      : run.name + ' 在 ' + visit.name + ' ' + action + choice.label + '，'
      + (delta ? '全程用时' + (delta > 0 ? '增加 ' : '减少 ') + Math.abs(delta) + ' 秒。' : '全程用时未变。');
  } catch (error) {
    occupancyFeedback.textContent = error.message;
  } finally {
    occupancy.applying = false;
  }
}

function occupancyLaneChoice(selection, lane) {
  if (selection?.entry.visit.stationId === lane.dataset.station) return selection.choices.get(lane.dataset.platform);
}

function renderOccupancyLane(station, platform, entries, conflicts, { start, span, tick, minorTick, plotWidth, measureLabel, runColor }) {
  const row = make('div', '', 'occupancy-row');
  row.dataset.bypass = String(!platform.id);
  const track = make('div', '', 'occupancy-track');
  track.append(make('span', platform.name, 'occupancy-track-name'));
  row.append(track);
  const lane = make('div', '', 'occupancy-lane');
  lane.dataset.platform = platform.id;
  lane.dataset.station = station.id;
  row.tabIndex = -1;
  lane.style.setProperty('--tick-width', (tick / span * 100) + '%');
  lane.style.setProperty('--subtick-width', (minorTick / span * 100) + '%');
  lane.style.backgroundPositionX = (-start % tick / span * plotWidth) + 'px, '
    + (-start % minorTick / span * plotWidth) + 'px';
  const position = (node, entry) => {
    const left = Math.min(100, Math.max(0, (entry.start - start) / span * 100));
    const right = Math.min(100, (entry.end - start) / span * 100);
    node.style.setProperty('--start', left + '%');
    node.style.setProperty('--duration', (right - left) + '%');
    return [left * plotWidth / 100, right * plotWidth / 100];
  };
  const visible = entry => entry.start < start + span && entry.end > start;
  const flagged = new Set();
  for (const conflict of conflicts) {
    flagged.add(conflict.first);
    flagged.add(conflict.second);
    if (!visible(conflict)) continue;
    const overlap = make('div', '', 'occupancy-overlap');
    position(overlap, conflict);
    lane.append(overlap);
  }
  const slotEnds = [];
  const connectionSlots = new Map();
  const labels = { Stop: '停站', Pass: '通过', Bypass: '无站台通过' };
  for (const entry of entries.filter(visible)) {
    const block = make('button', '', 'occupancy-mark occupancy-block');
    const fill = make('span', '', 'occupancy-block-fill');
    const kind = platform.id ? entry.visit.kind : 'Bypass';
    block.dataset.kind = kind;
    if (entry.connection) {
      block.dataset.joinStart = String(entry !== entry.connection.before);
      block.dataset.joinEnd = String(entry !== entry.connection.after);
    }
    block.style.setProperty('--train-color', runColor(entry.run));
    block.dataset.conflict = String(flagged.has(entry));
    block.dataset.entry = occupancyKey(entry);
    block.dataset.run = entry.run.id;
    const name = entry.run.name;
    const times = kind === 'Bypass' ? clock(entry.visit.arrive) : clock(Math.floor(entry.start)) + '–' + clock(Math.ceil(entry.end));
    block.title = name + ' · ' + station.name + ' · ' + platform.name + ' · ' + labels[kind] + ' · ' + times
      + (flagged.has(entry) ? ' · 有占用冲突' : '');
    block.setAttribute('aria-label', block.title);
    const [left, right] = position(block, entry);
    if (right - left >= measureLabel(name) + 10) fill.textContent = name;
    block.append(fill);
    const slot = slotEnds.findIndex(end => end <= left - 12);
    const level = connectionSlots.get(entry.connection) ?? (slot < 0 ? slotEnds.length : slot);
    if (entry.connection) {
      connectionSlots.set(entry.connection, level);
      slotEnds[level] = Math.max(left + 2, Math.min(plotWidth, (entry.connection.after.end - start) / span * plotWidth));
    } else slotEnds[level] = Math.max(left + 2, right);
    block.style.top = (8 + level * 26) + 'px';
    block.onclick = event => selectOccupancyEntry(entry, event.shiftKey);
    block.draggable = entry.visit.platforms.some(option => option.id !== entry.visit.platformId) && !unavailableRuns.has(entry.run.id);
    block.ondragstart = event => {
      occupancy.drag = selectOccupancyEntry(entry);
      if (!occupancy.drag) { event.preventDefault(); return; }
      event.dataTransfer.setData('text/plain', entry.run.name);
      event.dataTransfer.effectAllowed = 'move';
    };
    block.ondragend = () => {
      occupancy.drag = null;
      $('occupancy-timeline').querySelector('[data-hover]')?.removeAttribute('data-hover');
    };
    lane.append(block);
  }
  lane.style.height = Math.max(34, 8 + slotEnds.length * 26) + 'px';
  lane.onclick = event => {
    if (event.target.closest('[data-entry]')) return;
    const selection = occupancy.selected;
    if (occupancyLaneChoice(selection, lane)?.routes) changeOccupancyPlatform(selection, platform.id);
  };
  lane.ondragover = event => {
    const choice = occupancyLaneChoice(occupancy.drag, lane);
    if (!choice || choice.error) return;
    event.preventDefault();
    event.dataTransfer.dropEffect = 'move';
    lane.dataset.hover = choice.routes ? 'true' : 'false';
  };
  lane.ondragleave = event => { if (!lane.contains(event.relatedTarget)) delete lane.dataset.hover; };
  lane.ondrop = event => {
    const selection = occupancy.drag;
    delete lane.dataset.hover;
    const choice = occupancyLaneChoice(selection, lane);
    if (!choice || choice.error) return;
    event.preventDefault();
    changeOccupancyPlatform(selection, platform.id);
  };
  row.append(lane);
  return row;
}

function renderPlatformOccupancy() {
  if ($('occupancy-view').hidden || !editor.data) return;
  const stations = orderedOccupancyStations(editor.data.routes, editor.sections);
  const selectedStation = occupancyStation.value;
  occupancyStation.replaceChildren(new Option('选择车站', ''),
    ...stations.map(station => new Option(station.name, station.id)));
  occupancyStation.value = stations.some(station => station.id === selectedStation) ? selectedStation : '';
  occupancyStation.disabled = !stations.length;
  const entries = platformOccupancies(editor.runs, editor.operations);
  const conflicts = occupancyConflicts(entries);
  occupancy.end = entries.reduce((end, entry) => Math.max(end, Math.ceil(entry.end / 3600) * 3600), DAY);
  const tick = [60, 120, 300, 600, 900, 1800, 3600, 7200, 14400, 21600, 43200]
    .find(step => step >= occupancy.span / 9) ?? 43200;
  const minorTick = tick / (tick % 5 === 0 && tick % 4 !== 0 ? 5 : 4);
  occupancy.start ??= Math.floor((entries[0]?.start ?? 7 * 3600) / tick) * tick;
  const { start, span } = occupancyRange(occupancy.start, occupancy.span, occupancy.end);
  Object.assign(occupancy, { start, span });
  $('occupancy-period').textContent = clock(Math.floor(start), false) + ' – ' + clock(Math.floor(start + span), false);
  $('occupancy-prev').disabled = start === 0;
  $('occupancy-next').disabled = start + span >= occupancy.end;
  const axis = make('div', '', 'occupancy-axis');
  const scale = make('div', '', 'occupancy-scale');
  for (let time = Math.ceil(start / tick) * tick; time <= start + span; time += tick) {
    const label = make('span', clock(time, false));
    label.style.left = ((time - start) / span * 100) + '%';
    label.dataset.hour = String(time % 3600 === 0);
    label.dataset.edge = String(time - start < span * 0.02);
    scale.append(label);
  }
  const headings = make('div', '', 'occupancy-track occupancy-axis-headings');
  headings.append(make('span', '车站'), make('span', '站台'));
  axis.append(headings, scale);
  const timeline = $('occupancy-timeline');
  const viewport = $('occupancy-viewport');
  const { scrollTop, scrollLeft } = viewport;
  const style = getComputedStyle(timeline);
  const plotWidth = timeline.clientWidth - parseFloat(style.getPropertyValue('--board-station-width'))
    - parseFloat(style.getPropertyValue('--board-track-width')) - parseFloat(style.getPropertyValue('--board-gutter'));
  const labelContext = document.createElement('canvas').getContext('2d');
  labelContext.font = '600 11px ' + style.getPropertyValue('--mono');
  const measureLabel = name => labelContext.measureText(name).width;
  const routeColors = new Map(editor.data.routes.map((route, index) => [route.id, typeColor(index)]));
  const runColor = run => routeColors.get(run.route.id) ?? typeColor(-1);
  const entriesByStation = Map.groupBy(entries, entry => entry.visit.stationId);
  const conflictsByPlatform = Map.groupBy(conflicts, conflict => conflict.first.visit.platformId);
  const stationGroups = stations.map(station => {
    const group = make('section', '', 'occupancy-station-group');
    group.dataset.stationGroup = station.id;
    const name = make('h3', station.name, 'occupancy-station-name');
    const heading = make('div', '', 'occupancy-station-heading');
    heading.append(name);
    const platforms = make('div', '', 'occupancy-platforms');
    const byPlatform = Map.groupBy(entriesByStation.get(station.id) ?? [], entry => entry.visit.platformId ?? '');
    const tracks = station.tracks.map(track => ({ ...track, name: occupancyPlatformLabel(track, station.tracks) }));
    if (byPlatform.has('') || !tracks.length) {
      tracks.push({ id: '', name: byPlatform.has('') ? '无站台通过' : '—' });
    }
    for (const track of tracks) {
      platforms.append(renderOccupancyLane(station, track, byPlatform.get(track.id) ?? [],
        conflictsByPlatform.get(track.id) ?? [], { start, span, tick, minorTick, plotWidth, measureLabel, runColor }));
    }
    group.append(heading, platforms);
    return group;
  });
  const empty = make('p', '当前线路没有可显示的车站。', 'occupancy-empty');
  timeline.replaceChildren(axis, ...(stationGroups.length ? stationGroups : [empty]));
  viewport.scrollTo(scrollLeft, scrollTop);
  prepareOccupancyDiagram(stations, { start, span, tick, minorTick }, runColor);
  $('occupancy-issues').dataset.conflicts = String(conflicts.length > 0);
  $('occupancy-issue-count').textContent = conflicts.length ? '可能冲突 · ' + conflicts.length + ' 处' : '全线无同站台占用冲突';
  const stationsById = new Map(stations.map(station => [station.id, station]));
  $('occupancy-conflicts').replaceChildren(...conflicts.map(({ first, second, start, end }) => {
    const station = stationsById.get(first.visit.stationId);
    const track = station?.tracks.find(track => track.id === first.visit.platformId);
    const platformName = track ? occupancyPlatformLabel(track, station.tracks) : first.visit.platformId;
    const item = make('li', '');
    const button = make('button', '');
    button.append(
      make('strong', first.run.name + ' / ' + second.run.name, 'occupancy-issue-trains'),
      make('span', first.visit.name + ' · 站台 ' + platformName, 'occupancy-issue-platform'),
      make('time', clock(Math.floor(start)) + '–' + clock(Math.ceil(end)), 'occupancy-issue-time'),
    );
    button.onclick = () => {
      occupancy.start = Math.max(0, Math.floor((start - tick) / tick) * tick);
      renderPlatformOccupancy();
      jumpToOccupancyStation(first.visit.stationId, first.visit.platformId);
    };
    item.append(button);
    return item;
  }));
  renderOccupancyTargets();
}

$('show-occupancy').onclick = () => {
  showView(false, true);
  $('route-picker').hidden = true;
  renderPlatformOccupancy();
};
function jumpToOccupancyStation(stationId, platformId) {
  const scroll = $('occupancy-viewport');
  const group = scroll.querySelector('[data-station-group="' + CSS.escape(stationId) + '"]');
  const row = platformId ? group?.querySelector('[data-platform="' + CSS.escape(platformId) + '"]')?.parentElement : group;
  if (!row) return;
  const preview = $('occupancy-diagram-viewport');
  const label = [...preview.querySelectorAll('[data-station-label]')].find(item => item.dataset.stationLabel === stationId);
  if (label) preview.scrollTop += label.getBoundingClientRect().top - preview.getBoundingClientRect().top - 12;
  scroll.scrollTop += row.getBoundingClientRect().top - scroll.getBoundingClientRect().top
    - scroll.querySelector('.occupancy-axis').offsetHeight;
  if (platformId) {
    scroll.scrollLeft = 0;
    $('occupancy-diagram-viewport').scrollLeft = 0;
    row.focus({ preventScroll: true });
  }
}

occupancyStation.onchange = () => jumpToOccupancyStation(occupancyStation.value);
$('occupancy-prev').onclick = () => {
  shiftOccupancyTime(occupancy.start - occupancy.span);
};
$('occupancy-next').onclick = () => {
  shiftOccupancyTime(occupancy.start + occupancy.span);
};
$('occupancy-zoom-in').onclick = () => zoomOccupancy(2 / 3);
$('occupancy-zoom-out').onclick = () => zoomOccupancy(1.5);
$('occupancy-fit').onclick = () => zoomOccupancy(Infinity);
globalThis.addEventListener?.('resize', () => {
  if (!occupancy.drag && !occupancy.applying) renderPlatformOccupancy();
});
