'use strict';

function secondMarkTime(seconds) {
  return seconds == null ? null : Math.ceil(seconds / 15) * 15;
}

const DAY = 86400;

function dayTime(time) {
  return time - Math.floor(time / DAY) * DAY;
}

function forEachDaySegment(start, end, draw) {
  const [first, last] = start[0] <= end[0] ? [start, end] : [end, start];
  if (first[0] === last[0]) {
    const time = dayTime(first[0]);
    draw([time, first[1]], [time, last[1]]);
    return;
  }
  const ordinate = time => first[1] + (last[1] - first[1]) * (time - first[0]) / (last[0] - first[0]);
  for (let day = Math.floor(first[0] / DAY) * DAY; day < last[0]; day += DAY) {
    const left = Math.max(first[0], day);
    const right = Math.min(last[0], day + DAY);
    draw([left - day, ordinate(left)], [right - day, ordinate(right)]);
  }
}

function parseBatchDepartures(expression, parseTime) {
  const match = /^(\d{1,2}:\d{2}(?::\d{2})?)(?:\s*\+\s*(\d+)\s*\*\s*(\d{1,2}:\d{2}(?::\d{2})?))?$/.exec(expression.trim());
  if (!match) throw Error('请填写首班时刻，或使用「首班时刻+重复次数*间隔」。');
  const [, firstTime, repeats, step] = match;
  const start = parseTime(firstTime);
  if (!repeats) return [start];
  const interval = parseTime(step);
  if (interval <= 0) throw Error('发车间隔须大于零。');
  const day = 86400;
  const dayStart = Math.floor(start / day) * day;
  const unique = new Set();
  // The second-of-day progression has at most one cycle of distinct departures.
  const first = start - dayStart;
  let offset = first;
  for (let index = 0; index <= Math.min(Number(repeats), day - 1); index++) {
    unique.add(dayStart + offset);
    offset = (offset + interval) % day;
    if (offset === first) break;
  }
  return [...unique].sort((a, b) => a - b);
}

function batchNumbers(pattern, count, existing) {
  const match = /^(.*?)([xX]+)([^xX]*)$/.exec(pattern.trim());
  if (!match || pattern.trim().length > 80) throw Error('编号规则须包含连续的 x，例如 Lxxx 或 L1xx。');
  const [, prefix, placeholders, suffix] = match;
  const max = 10n ** BigInt(placeholders.length) - 1n;
  const numbers = [];
  for (let value = 1n; value <= max && numbers.length < count; value++) {
    const number = prefix + String(value).padStart(placeholders.length, '0') + suffix;
    if (!existing.has(number)) numbers.push(number);
  }
  if (numbers.length !== count) throw Error('规则「' + pattern.trim() + '」的可用编号不足，请增加 x 的位数。');
  return numbers;
}

function stationVisits(route, stopTimes = [], legStarts = []) {
  const visits = [];
  route.stops.forEach((stop, index) => {
    if (index > 0) {
      for (const pass of route.legs[index - 1].passes ?? []) {
        const start = legStarts[index - 1];
        const end = stopTimes[index]?.arrive;
        const duration = route.legs[index - 1].millis;
        const timeAt = millis => start == null ? null : start + (end != null && duration > 0
          ? (end - start) * millis / duration : millis / 1000);
        const time = timeAt(pass.millis);
        visits.push({ ...pass, kind: 'Pass', legIndex: index - 1,
          arrive: time == null ? null : Math.round(time), depart: null,
          enter: timeAt(pass.enterMillis ?? pass.millis), exit: timeAt(pass.exitMillis ?? pass.millis) });
      }
    }
    const times = stopTimes[index];
    visits.push({ ...stop, kind: 'Stop', stopIndex: index, arrive: times?.arrive ?? null, depart: times?.depart ?? null });
  });
  return visits;
}

function stationLink(from, to) {
  return JSON.stringify([from, to].sort());
}

function railSections(routes, runs) {
  const stations = new Map();
  const links = new Map();
  const neighbors = new Map();
  for (const route of [...routes.filter(route => !route.error), ...runs.map(run => run.route)]) {
    const reference = runTimes({ route, original: route, start: 0, extra: {} });
    const visits = stationVisits(route, reference.stopTimes, reference.legStarts);
    for (const visit of visits) {
      if (!stations.has(visit.stationId)) {
        stations.set(visit.stationId, { id: visit.stationId, name: visit.name, tracks: [] });
        neighbors.set(visit.stationId, []);
      }
      const tracks = stations.get(visit.stationId).tracks;
      for (const platform of visit.platforms) {
        if (!tracks.some(track => track.id === platform.id)) tracks.push(platform);
      }
    }
    for (let index = 1; index < visits.length; index++) {
      const first = visits[index - 1], next = visits[index];
      if (first.stationId === next.stationId) continue;
      const key = stationLink(first.stationId, next.stationId);
      const runtime = Math.max(1, (next.arrive ?? next.depart) - (first.depart ?? first.arrive));
      if (!links.has(key)) {
        const link = { key, from: first.stationId, to: next.stationId, routes: new Set(), runtime };
        links.set(key, link);
        neighbors.get(link.from).push(link);
        neighbors.get(link.to).push(link);
      }
      const link = links.get(key);
      link.routes.add(route.id);
      link.runtime = Math.min(link.runtime, runtime);
    }
  }

  const sections = [];
  const visited = new Set();
  const continuation = (link, station) => {
    const choices = neighbors.get(station);
    if (choices.length !== 2) return;
    const next = choices.find(candidate => candidate !== link);
    if ([...link.routes].some(route => next.routes.has(route))) return next;
  };
  function walk(first, start) {
    const rows = [{ ...stations.get(start) }];
    const sectionLinks = [];
    let station = start;
    let link = first;
    while (link && !visited.has(link.key)) {
      visited.add(link.key);
      sectionLinks.push(link);
      rows.at(-1).runtimeToNext = link.runtime;
      station = station === link.from ? link.to : link.from;
      rows.push({ ...stations.get(station) });
      link = continuation(link, station);
    }
    const sectionRoutes = [...new Set(sectionLinks.flatMap(item => [...item.routes]))];
    sections.push({
      id: JSON.stringify(sectionLinks.map(item => item.key).sort()),
      rows,
      routes: sectionRoutes,
      name: rows[0].name + ' — ' + rows.at(-1).name + (sectionRoutes.length > 1 ? ' · 共线' : ''),
    });
  }
  for (const link of links.values()) {
    if (visited.has(link.key)) continue;
    if (!continuation(link, link.from)) walk(link, link.from);
    else if (!continuation(link, link.to)) walk(link, link.to);
  }
  // A circular corridor has no endpoint.
  for (const link of links.values()) {
    if (!visited.has(link.key)) walk(link, link.from);
  }
  const unplaced = routes.filter(route => route.error);
  if (unplaced.length) {
    const rows = [...new Map(unplaced.flatMap(route => route.stops.map(stop => [
      stop.stationId, { id: stop.stationId, name: stop.name, tracks: stop.platforms },
    ]))).values()];
    sections.push({ id: 'invalid-routes', name: '无法通行的交路', routes: unplaced.map(route => route.id),
      rows: rows.length ? rows : [{ id: '', name: '无有效站台', tracks: [] }] });
  }
  return sections;
}

const assignedRunMotion = new WeakMap();
const legMotionTimes = new WeakMap();
const minimumTerminalDwellSeconds = 8.4;

function sidingMotion(siding) {
  if (!(siding?.acceleration > 0 && siding.deceleration > 0)) return undefined;
  return { acceleration: siding.acceleration * 1e6, deceleration: siding.deceleration * 1e6, length: siding.vehicleLength ?? 0 };
}

function refreshAssignedRunMotion(runs, operations, depots) {
  const byId = new Map(runs.map(run => [run.id, run]));
  runs.forEach(run => assignedRunMotion.delete(run));
  const byDepot = new Map(depots.map(depot => [depot.id, depot]));
  for (const operation of operations) {
    const depot = byDepot.get(operation.depotId);
    for (const outing of operation.outings) {
      const motion = sidingMotion(depot?.sidings.find(siding => siding.id === outing.sidingId));
      if (!motion) continue;
      for (const id of outing.runs) {
        const run = byId.get(id);
        if (run?.useMotionTiming) assignedRunMotion.set(run, motion);
      }
    }
  }
}

// Matches the server's stop-to-stop calculation in TimetableBraking, in metres and seconds.
function motionLegSeconds(leg, { acceleration, deceleration, length }) {
  if (!leg.edges?.length || leg.edges.some(edge => !Number.isFinite(edge.length) || !(edge.speed > 0))) {
    return leg.millis / 1000;
  }
  if (!legMotionTimes.has(leg)) legMotionTimes.set(leg, new Map());
  const cached = legMotionTimes.get(leg);
  const key = JSON.stringify([acceleration, deceleration, length]);
  if (cached.has(key)) return cached.get(key);
  const sections = [];
  const isTurn = (before, after) => before?.id === after?.id && before?.from === after?.to && before?.to === after?.from;
  let skip = 0;
  for (let index = 1; index < leg.edges.length; index++) {
    const edge = leg.edges[index];
    if (isTurn(leg.edges[index - 1], edge)) skip = length;
    const span = edge.length - skip;
    skip = Math.max(0, -span);
    if (span > 0) sections.push({ span, limit: edge.speed, turnAfter: isTurn(edge, leg.edges[index + 1]) });
  }
  const entry = new Array(sections.length + 1).fill(0);
  for (let index = sections.length - 1; index >= 0; index--) {
    const { span, limit, turnAfter } = sections[index];
    const exit = turnAfter ? 0 : entry[index + 1];
    entry[index] = Math.min(limit, Math.sqrt(exit ** 2 + 2 * deceleration * span));
  }
  let duration = 0;
  let speed = 0;
  sections.forEach(({ span, limit, turnAfter }, index) => {
    speed = Math.min(speed, entry[index]);
    const exit = turnAfter ? 0 : Math.min(entry[index + 1], Math.sqrt(speed ** 2 + 2 * acceleration * span));
    const peak = Math.min(limit, Math.sqrt((2 * acceleration * deceleration * span
      + deceleration * speed ** 2 + acceleration * exit ** 2) / (acceleration + deceleration)));
    const up = Math.max(0, (peak - speed) / acceleration);
    const down = Math.max(0, (peak - exit) / deceleration);
    const cruise = Math.max(0, span - (speed + peak) / 2 * up - (peak + exit) / 2 * down);
    duration += up + down + cruise / peak;
    speed = exit;
  });
  cached.set(key, duration);
  return duration;
}

function runTimes(run, useLegacyRailSpeeds = false, selectedMotion = assignedRunMotion.get(run)) {
  const preset = run.accelerationPreset ?? run.original.defaultAcceleration;
  const motion = !useLegacyRailSpeeds && run.useMotionTiming
    ? selectedMotion ?? (preset > 0 ? { acceleration: preset, deceleration: preset, length: 0 } : null) : null;
  if (!motion && !useLegacyRailSpeeds && run.savedTiming?.length === run.route.stops.length) {
    const stopTimes = run.savedTiming.map(({ arrive, depart }) => ({
      arrive: arrive == null ? null : run.start + arrive,
      depart: depart == null ? null : run.start + depart,
    }));
    return { stopTimes, legStarts: stopTimes.slice(0, -1).map(stop => stop.depart ?? stop.arrive) };
  }
  const stopTimes = [{ arrive: null, depart: run.start }];
  const legStarts = [];
  let time = run.start;
  run.route.legs.forEach((leg, index) => {
    legStarts.push(time);
    const field = useLegacyRailSpeeds ? 'legacyMillis' : 'millis';
    const original = run.original.legs[index];
    time += motion ? Math.ceil(Math.max(motionLegSeconds(original, motion), motionLegSeconds(leg, motion)))
      : Math.round(Math.max(original[field], leg[field]) / 1000);
    const arrive = time;
    const dwell = Math.round(Math.max(run.original.stops[index + 1].dwellMillis,
      run.route.stops[index + 1].dwellMillis) / 1000) + (run.extra[index + 1] ?? 0);
    const terminal = index + 1 === run.route.stops.length - 1;
    if (!terminal) time += dwell;
    stopTimes.push({ arrive, depart: terminal ? null : time });
  });
  return { stopTimes, legStarts };
}

function usesLegacyRailTiming(run) {
  if (!run.savedTiming?.length) return false;
  const legacy = runTimes(run, true).stopTimes;
  if (!run.savedTiming.every((stop, index) =>
    (stop.arrive == null ? null : run.start + stop.arrive) === legacy[index]?.arrive
    && (stop.depart == null ? null : run.start + stop.depart) === legacy[index]?.depart)) return false;
  const corrected = runTimes({ ...run, savedTiming: undefined }).stopTimes;
  return legacy.some((stop, index) => stop.arrive !== corrected[index].arrive || stop.depart !== corrected[index].depart);
}

function chronologicalRunIds(ids, runs) {
  return [...ids].sort((a, b) => runs.get(a).start - runs.get(b).start);
}

function sectionTrains(section, runs, routes, operations) {
  const result = [];
  const assignments = new Map();
  const runsById = new Map(runs.map(run => [run.id, run]));
  for (const operation of operations) {
    for (const outing of operation.outings) {
      const ids = chronologicalRunIds(outing.runs.filter(id => runsById.has(id)), runsById);
      ids.forEach((id, index) => assignments.set(id, {
        number: operation.number, previousId: ids[index - 1], nextId: ids[index + 1],
        out: index === 0 && outing.sidingId ? outing.plannedOut : null,
        back: index === ids.length - 1 && outing.sidingId ? outing.plannedIn : null,
      }));
    }
  }
  const rowLinks = new Map(section.rows.slice(1).map((row, index) => [stationLink(section.rows[index].id, row.id), index]));
  for (const run of runs) {
    const { stopTimes, legStarts } = runTimes(run);
    const visits = stationVisits(run.route, stopTimes, legStarts);
    const assignment = assignments.get(run.id);
    let train, previousRow;
    for (let index = 1; index < visits.length; index++) {
      const first = visits[index - 1], next = visits[index];
      const row = rowLinks.get(stationLink(first.stationId, next.stationId));
      if (first.stationId === next.stationId) continue;
      if (row == null) {
        train = undefined;
        continue;
      }
      const reverse = section.rows[row].id !== first.stationId;
      const from = row + Number(reverse), to = row + Number(!reverse);
      if (!train || train.direction !== Number(reverse) || previousRow !== from) {
        train = { id: run.id, number: run.name, name: run.route.name, direction: Number(reverse),
          type: routes.findIndex(route => route.id === run.route.id), canceled: false, nextId: assignment?.nextId,
          operations: assignment ? [assignment.number] : [], annotations: [],
          stops: section.rows.map(() => ({ kind: 'Outside', arrive: null, depart: null })) };
        result.push(train);
        const preceding = visits[index - 2];
        if (preceding && preceding.stationId !== first.stationId && !rowLinks.has(stationLink(preceding.stationId, first.stationId))) {
          train.externalInRow = from;
        }
      }
      const following = visits[index + 1];
      if (following && following.stationId !== next.stationId && !rowLinks.has(stationLink(next.stationId, following.stationId))) {
        train.externalOutRow = to;
      }
      for (const [order, visit] of [[from, first], [to, next]]) {
        const track = section.rows[order].tracks.findIndex(item => item.id === visit.platformId);
        train.stops[order] = { kind: visit.kind, arrive: visit.arrive, depart: visit.depart,
          platformId: visit.platformId, track };
      }
      if (index === 1) train.startRow = from;
      if (index === visits.length - 1) train.endRow = to;
      previousRow = to;
    }
  }
  const visibleStarts = new Set(result.filter(train => train.startRow != null).map(train => train.id));
  const visibleEnds = new Set(result.filter(train => train.endRow != null).map(train => train.id));
  return result.map(train => {
    const assignment = assignments.get(train.id);
    const stops = train.direction ? train.stops.toReversed() : train.stops;
    const stopIndex = row => train.direction ? stops.length - 1 - row : row;
    if (train.startRow != null && Number.isFinite(assignment?.out)) {
      const index = stopIndex(train.startRow);
      train.annotations.push({ index, time: assignment.out, depot: 'out', text: '出库', operations: [assignment.number] });
    }
    if (train.endRow != null && Number.isFinite(assignment?.back)) {
      const index = stopIndex(train.endRow);
      train.annotations.push({ index, time: assignment.back, depot: 'in', text: '回库', operations: [assignment.number] });
    }
    const next = runsById.get(assignment?.nextId);
    const previous = runsById.get(assignment?.previousId);
    const nextEndpoint = train.endRow != null && next && {
      id: next.id, number: next.name, ...next.route.stops[0], depart: next.start,
    };
    const previousEndpoint = train.startRow != null && previous && {
      id: previous.id, number: previous.name, ...previous.route.stops.at(-1),
      arrive: runTimes(previous).stopTimes.at(-1).arrive,
    };
    const incoming = previousEndpoint && !visibleEnds.has(previous.id);
    const outgoing = nextEndpoint && !visibleStarts.has(next.id);
    const entry = incoming ? train.startRow : train.externalInRow;
    const exit = outgoing ? train.endRow : train.externalOutRow;
    if (entry != null) {
      const index = stopIndex(entry);
      train.annotations.push({ index, left: true, time: stops[index].arrive ?? stops[index].depart,
        text: incoming ? '外部接续自 ' + previous.name : '从区间外接入' });
    }
    if (exit != null) {
      const index = stopIndex(exit);
      train.annotations.push({ index, left: false, time: stops[index].depart ?? stops[index].arrive,
        text: outgoing ? '外部接续至 ' + next.name : '继续驶出区间' });
    }
    return { ...train, stops, nextEndpoint, previousEndpoint };
  });
}

function findTurns(trains, stations = []) {
  const starts = new Map();
  const ends = new Map();
  for (const train of trains) {
    if (train.startRow != null) starts.set(train.id, train);
    if (train.endRow != null) ends.set(train.id, train);
  }
  const turns = [];
  const addTurn = (before, after, row, terminal, origin) => {
    if (!terminal?.platformId || !origin?.platformId || terminal.platformId === origin.platformId) return;
    const { arrive } = terminal;
    const { depart } = origin;
    if (arrive == null || depart == null || depart < arrive) return;
    turns.push({ before, after, row, arrive, depart });
  };
  for (const train of trains) {
    const next = starts.get(train.nextId);
    const row = train.endRow;
    const terminal = train.stops.find(stop => stop.row === row);
    if (next && next.startRow === row) {
      addTurn(train, next, row, terminal, next.stops.find(stop => stop.row === row));
    } else if (train.nextEndpoint && stations[row]?.id === train.nextEndpoint.stationId) {
      addTurn(train, train.nextEndpoint, row, terminal, train.nextEndpoint);
    }
    const previous = train.previousEndpoint;
    const start = train.startRow;
    if (previous && !ends.has(previous.id) && stations[start]?.id === previous.stationId) {
      addTurn(previous, train, start, previous, train.stops.find(stop => stop.row === start));
    }
  }
  return turns;
}
