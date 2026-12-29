'use strict';

const transferPaths = new Map();

function transferPath(fromPlatformId, toPlatformId, sidingId) {
  const key = JSON.stringify([fromPlatformId, toPlatformId, sidingId]);
  if (!transferPaths.has(key)) {
    transferPaths.set(key, api('transfer', { fromPlatformId, toPlatformId, sidingId }).catch(error => {
      transferPaths.delete(key);
      throw error;
    }));
  }
  return transferPaths.get(key);
}

function calculateTransfers(outing, ids, runs, retry = false) {
  const requests = [];
  for (let index = 1; index < ids.length; index++) {
    const before = runs.get(ids[index - 1]);
    const after = runs.get(ids[index]);
    const origin = before.route.stops.at(-1);
    const destination = after.route.stops[0];
    if (origin.platformId !== destination.platformId) {
      requests.push({ beforeId: before.id, afterId: after.id,
        fromPlatformId: origin.platformId, toPlatformId: destination.platformId });
    }
  }
  const key = JSON.stringify([outing.sidingId, requests]);
  if (!retry && outing.transfers?.key === key) return outing.transfers;
  const calculation = { key, paths: [], errors: [] };
  outing.transfers = calculation;
  calculation.result = Promise.all(requests.map(async request => {
    try {
      const transfer = await transferPath(request.fromPlatformId, request.toPlatformId, outing.sidingId || '');
      return { ...request, ...transfer };
    } catch (error) {
      return { ...request, error: error.message };
    }
  })).then(results => {
    if (outing.transfers === calculation) {
      calculation.paths = results.filter(item => item.path);
      calculation.errors = results.filter(item => item.error);
      if (requests.length && editor.operations.some(operation => operation.outings.includes(outing))) scheduleEditorTrainRefresh();
    }
  });
  return calculation;
}

function outingDeadheads(outing, ids, runs) {
  if (!ids.length) return [];
  const first = runs.get(ids[0]);
  const last = runs.get(ids.at(-1));
  const movements = [];
  const add = (kind, path, start, before, after) => {
    if (!path?.edges.length || !Number.isFinite(start)) return;
    const endpointPlatform = kind === 'depot-out' ? after.route.stops[0].platformId
      : kind === 'depot-in' ? before.route.stops.at(-1).platformId : null;
    const number = kind === 'depot-out' ? outing.departureNumber || '' : '';
    movements.push({ kind, serviceType: '回送', path, start, endpointPlatform, number, beforeId: before?.id, afterId: after?.id });
  };
  add('depot-out', outing.calculation?.outbound?.path, outing.plannedOut, null, first);
  for (const transfer of outing.transfers?.paths ?? []) {
    const before = runs.get(transfer.beforeId);
    const after = runs.get(transfer.afterId);
    add('transfer', transfer.path, runTimes(before).stopTimes.at(-1).arrive + (transfer.originDwellMillis ?? 0) / 1000,
      before, after);
  }
  add('depot-in', outing.calculation?.inbound?.path, runTimes(last).stopTimes.at(-1).arrive
    + (outing.calculation?.inbound?.dwellMillis ?? 0) / 1000, last, null);
  return movements;
}

function projectDeadheads(section, routes, movements) {
  if (!movements.length) return [];
  const links = new Map(section.rows.slice(1).map((row, index) =>
    [stationLink(section.rows[index].id, row.id), index]));
  const railPositions = new Map();
  for (const route of routes) {
    route.legs.forEach((leg, index) => {
      const stations = [
        { ...route.stops[index], millis: 0 }, ...(leg.passes ?? []),
        { ...route.stops[index + 1], millis: leg.millis },
      ];
      let begin = 0;
      for (const edge of leg.edges ?? []) {
        const end = begin + edge.millis;
        if (edge.millis > 0) {
          for (let stop = 1; stop < stations.length; stop++) {
            const from = stations[stop - 1], to = stations[stop];
            const row = links.get(stationLink(from.stationId, to.stationId));
            const first = Math.max(begin, from.millis), last = Math.min(end, to.millis);
            if (row == null || last <= first) continue;
            const reverse = section.rows[row].id !== from.stationId;
            const position = millis => row + (reverse ? 1 : 0)
              + (reverse ? -1 : 1) * (millis - from.millis) / (to.millis - from.millis);
            if (!railPositions.has(edge.id)) railPositions.set(edge.id, []);
            const pieces = railPositions.get(edge.id);
            const piece = { node: edge.from, first: (first - begin) / edge.millis,
              last: (last - begin) / edge.millis, fromRow: position(first), toRow: position(last) };
            // Opposite or parallel service routes can give the same rail a second projection.
            if (!pieces.some(item => item.node === piece.node && item.first === piece.first && item.last === piece.last
                && Math.abs(item.fromRow - piece.fromRow) < 0.001 && Math.abs(item.toRow - piece.toRow) < 0.001)) {
              pieces.push(piece);
            }
          }
        }
        begin = end;
      }
    });
  }
  return movements.map(movement => {
    const pieces = [];
    let elapsed = 0;
    let runsAlongLine = false;
    for (const edge of movement.path.edges) {
      const positions = railPositions.get(edge.id) ?? [];
      // Prefer the matching direction when more than one service uses the same track.
      const direct = positions.filter(position => position.node === edge.from);
      for (const position of direct.length ? direct : positions) {
        if (edge.millis <= 0) continue;
        if (movement.endpointPlatform == null || edge.platformId !== movement.endpointPlatform) runsAlongLine = true;
        const reverse = position.node !== edge.from;
        const first = reverse ? 1 - position.last : position.first;
        const last = reverse ? 1 - position.first : position.last;
        pieces.push({
          start: movement.start + (elapsed + first * edge.millis) / 1000,
          end: movement.start + (elapsed + last * edge.millis) / 1000,
          fromRow: reverse ? position.toRow : position.fromRow,
          toRow: reverse ? position.fromRow : position.toRow,
        });
      }
      elapsed += edge.millis;
    }
    const groups = [];
    if (runsAlongLine) {
      pieces.sort((a, b) => a.start - b.start || b.end - a.end);
      for (const piece of pieces) {
        const group = groups.at(-1);
        const previous = group?.at(-1);
        if (previous && piece.end <= previous.end + 0.001) continue;
        if (previous && piece.start <= previous.end + 0.001) {
          group.push({ ...piece, start: previous.end, fromRow: previous.toRow });
        } else {
          groups.push([piece]);
        }
      }
    }
    return { ...movement, pieces: groups.flat(), groups };
  }).filter(movement => movement.pieces.length);
}

function editorDeadheads(section, trains) {
  const runs = new Map(editor.runs.map(run => [run.id, run]));
  const movements = editor.operations.flatMap(operation => operation.outings.flatMap(outing =>
    outingDeadheads(outing, chronologicalRunIds(outing.runs, runs), runs)));
  const routes = [...editor.data.routes, ...editor.runs.filter(run => run.route !== run.original).map(run => run.route)];
  const projected = projectDeadheads(section, routes, movements);
  const firstOnLine = new Map();
  const lastOnLine = new Map();
  const entryKey = movement => movement.afterId;
  const exitKey = movement => movement.beforeId;
  for (const candidate of editor.sections) {
    for (const movement of candidate === section ? projected : projectDeadheads(candidate, routes, movements)) {
      if (movement.kind === 'depot-out') {
        const first = movement.pieces[0].start;
        firstOnLine.set(entryKey(movement), Math.min(first, firstOnLine.get(entryKey(movement)) ?? Infinity));
      } else if (movement.kind === 'depot-in') {
        const last = movement.pieces.at(-1).end;
        lastOnLine.set(exitKey(movement), Math.max(last, lastOnLine.get(exitKey(movement)) ?? -Infinity));
      }
    }
  }
  for (const train of trains) {
    train.annotations = train.annotations.filter(note => {
      if (note.depot === 'out') return !firstOnLine.has(train.id);
      if (note.depot === 'in') return !lastOnLine.has(train.id);
      return true;
    });
  }
  const starts = new Set(trains.filter(train => train.startRow != null).map(train => train.id));
  const ends = new Set(trains.filter(train => train.endRow != null).map(train => train.id));
  for (const movement of projected) {
    movement.markers = movement.groups.flatMap((group, index) => {
      const first = group[0];
      const last = group.at(-1);
      const atStart = index === 0 && ends.has(movement.beforeId) && Math.abs(first.start - movement.start) < 0.001;
      const atEnd = index === movement.groups.length - 1 && starts.has(movement.afterId)
        && Math.abs(last.end - movement.start - movement.path.millis / 1000) < 0.001;
      const entry = movement.kind === 'depot-out' && firstOnLine.get(entryKey(movement)) === first.start ? '出库' : '转入';
      const exit = movement.kind === 'depot-in' && lastOnLine.get(exitKey(movement)) === last.end ? '回库' : '转出';
      return [
        ...atStart ? [] : [{ time: first.start, row: first.fromRow, text: entry }],
        ...atEnd ? [] : [{ time: last.end, row: last.toRow, text: exit }],
      ];
    });
  }
  return projected;
}
