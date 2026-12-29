const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const { test } = require('node:test');

const context = vm.createContext({});
const model = path.join(__dirname, '../../main/resources/timetable/graph-model.js');
vm.runInContext(fs.readFileSync(model, 'utf8'), context);
const railSections = context.railSections;
const sectionTrains = context.sectionTrains;

function stop(name, platform = '1') {
  const platformId = name + platform;
  return { stationId: name, name, platformId, platforms: [{ id: platformId, name: platform }], dwellMillis: 0 };
}

function route(id, stops, passes = []) {
  return { id, name: id, stops, legs: stops.slice(1).map((_, index) => ({
    millis: 60_000, passes: passes[index] ?? [],
  })) };
}

function run(route) {
  return { id: route.id, name: route.name, route, original: route, start: 28_800, extra: {} };
}

test('section travel and dwell use real seconds across midnight', () => {
  const line = route('Local', [stop('A'), { ...stop('B'), dwellMillis: 20_000 }, stop('C')]);
  line.legs[0].millis = 300_000;
  line.legs[1].millis = 120_000;
  const { stopTimes } = context.runTimes({ ...run(line), start: 86_280, extra: { 1: 10 } });
  assert.equal(stopTimes[1].arrive, 86_580);
  assert.equal(stopTimes[1].depart - stopTimes[1].arrive, 30);
  assert.equal(stopTimes[2].arrive - stopTimes[1].depart, 120);
});

test('reopened timetables retain saved elapsed stop times when moved across midnight', () => {
  const line = route('Local', [stop('A'), stop('B'), stop('C')]);
  const imported = {
    ...run(line), start: 86_280,
    savedTiming: [{ arrive: null, depart: 0 }, { arrive: 300, depart: 330 }, { arrive: 450, depart: null }],
  };
  const { stopTimes, legStarts } = context.runTimes(imported);
  assert.equal(stopTimes[1].arrive, 86_580);
  assert.equal(stopTimes[1].depart, 86_610);
  assert.equal(stopTimes[2].arrive, 86_730);
  assert.equal(legStarts[1], 86_610);
});

test('blank acceleration uses the MTR default until an assigned siding is refreshed', () => {
  const line = route('Local', [stop('A'), stop('B')]);
  line.defaultAcceleration = 4;
  line.legs[0].edges = [
    { id: 'origin', from: '0', to: '1', length: 20, speed: 10 },
    { id: 'line', from: '1', to: '2', length: 100, speed: 20 },
  ];
  const trip = { ...run(line), useMotionTiming: true };
  const time = item => context.runTimes(item).stopTimes.at(-1).arrive - item.start;
  assert.equal(time(trip), 10);
  assert.equal(time({ ...trip, accelerationPreset: 1 }), 20);
  const operations = [{ depotId: 'depot', outings: [{ sidingId: 'siding', runs: [trip.id] }] }];
  const siding = { id: 'siding', acceleration: 0.000001, deceleration: 0.000004, vehicleLength: 0 };
  const depots = [{ id: 'depot', sidings: [siding] }];
  context.refreshAssignedRunMotion([trip], operations, depots);
  assert.equal(time(trip), 16);
  siding.acceleration = 0.000004;
  context.refreshAssignedRunMotion([trip], operations, depots);
  assert.equal(time(trip), 10);
  context.refreshAssignedRunMotion([trip], [], depots);
  assert.equal(time(trip), 10);
});

test('1003L migrates legacy cached speeds while retaining custom stop times', () => {
  const down = route('L1||down,n', [
    stop('sta1', '2'), { ...stop('sta2', '2'), dwellMillis: 10_000 },
    { ...stop('sta3'), dwellMillis: 10_000 }, stop('sta4'),
  ]);
  down.legs = [
    { millis: 12_240, legacyMillis: 255_600 },
    { millis: 13_608, legacyMillis: 282_960 },
    { millis: 15_976, legacyMillis: 330_336 },
  ];
  const imported = { ...run(down), name: '1003L', start: 600,
    savedTiming: [{ arrive: null, depart: 0 }, { arrive: 256, depart: 266 },
      { arrive: 549, depart: 559 }, { arrive: 889, depart: null }] };
  assert.equal(context.usesLegacyRailTiming(imported), true);
  const corrected = context.runTimes({ ...imported, savedTiming: undefined }).stopTimes;
  assert.deepEqual(Array.from(corrected, stop => stop.arrive), [null, 612, 636, 662]);
  imported.savedTiming[1].depart += 5;
  assert.equal(context.usesLegacyRailTiming(imported), false);
});

test('opposite directions, separate platforms and an intermediate pass use one station axis', () => {
  const local = route('Local', [stop('A'), stop('B'), stop('C')]);
  const express = route('Express', [stop('C', '2'), stop('A', '2')], [[{ ...stop('B'),
    platformId: undefined, millis: 30_000 }]]);
  const sections = railSections([local, express], []);
  assert.equal(sections.length, 1);
  const [section] = sections;
  assert.equal(section.rows.map(row => row.name).join(','), 'A,B,C');
  assert.equal(section.rows[0].tracks.map(track => track.name).join(','), '1,2');
  const trains = sectionTrains(section, [run(local), run(express)], [local, express], []);
  assert.equal(trains[0].stops.map(item => item.kind).join(','), 'Stop,Stop,Stop');
  assert.equal(trains[1].stops.map(item => item.kind).join(','), 'Stop,Pass,Stop');
  assert.equal(trains[1].stops[0].track, 1);
  assert.equal(trains[1].stops[1].arrive, 28_830);
});

test('a route that bypasses a station area can have its own section', () => {
  const local = route('Local', [stop('A'), stop('B'), stop('C')]);
  const bypass = route('Bypass', [stop('A'), stop('C')]);
  const sections = railSections([local, bypass], []);
  assert.equal(sections.map(section => section.rows.map(row => row.name).join(',')).sort().join('|'), 'A,B,C|A,C');
});

test('only consecutive runs in the same outing get a turn at their real endpoint', () => {
  const outbound = route('out', [stop('A'), stop('B')]);
  const inbound = route('in', [stop('B', '2'), stop('A', '2')]);
  const runs = [{ ...run(outbound), name: '101' }, { ...run(inbound), name: '101', start: 28_920 }];
  const [section] = railSections([outbound, inbound], []);
  const turns = outings => {
    const trains = sectionTrains(section, runs, [outbound, inbound], [{ number: 'U03', outings }]);
    for (const train of trains) {
      train.stops.forEach((stop, index) => { stop.row = train.direction ? train.stops.length - 1 - index : index; });
    }
    return context.findTurns(trains);
  };
  const [turn] = turns([{ runs: ['out', 'in'] }]);
  assert.equal(turn.before.id, 'out');
  assert.equal(turn.after.id, 'in');
  assert.equal(turn.arrive, 28_860);
  assert.equal(turn.depart, 28_920);
  assert.equal(turns([{ runs: ['out'] }, { runs: ['in'] }]).length, 0);
  runs[1].start = 28_850;
  assert.equal(turns([{ runs: ['out', 'in'] }]).length, 0);
});

test('running diagram JSON downloads with the browser document as the anchor parent', async () => {
  const anchor = { click() { clicked = true; }, remove() {} };
  let clicked = false;
  let file;
  const fileContext = vm.createContext({
    Blob, URL: { createObjectURL(blob) { file = blob; return 'blob:test'; }, revokeObjectURL() {} },
    setTimeout: callback => callback(),
    editor: { data: { line: 'L1' } }, message: {},
    make: () => anchor, $: () => ({}),
    document: { addEventListener() {}, body: { append(value) { assert.equal(value, anchor); } } },
  });
  vm.runInContext(fs.readFileSync(path.join(__dirname, '../../main/resources/timetable/timetable-tools.js'), 'utf8'), fileContext);
  fileContext.prepareTimetable = async () => ({ format: 'mtr-timetable', line: 'L1' });
  await fileContext.downloadTimetable();
  assert.equal(clicked, true);
  assert.equal(anchor.download, 'L1.mtr-timetable.json');
  assert.equal(JSON.parse(await file.text()).line, 'L1');
});

test('timetable export detects overlapping trips and cross-midnight outings', () => {
  vm.runInContext('const clock = String; const operationClock = String; const $ = () => ({}); const document = { addEventListener() {} };', context);
  vm.runInContext(fs.readFileSync(path.join(__dirname, '../../main/resources/timetable/timetable-tools.js'), 'utf8'), context);
  const outbound = route('out', [stop('A'), stop('B')]);
  const inbound = route('in', [stop('B'), stop('A')]);
  const runs = [
    { ...run(outbound), start: 86_390 },
    { ...run(inbound), start: 86_420 },
    { ...run(outbound), id: 'later', name: 'later', start: 86_600 },
  ];
  const routes = [outbound, inbound];
  const sections = railSections(routes, []);
  const operations = [{ number: 'U03', depotId: 'D', formation: 'A012', outings: [
    { sidingId: 'S', runs: ['in', 'out'], plannedOut: 86_300, plannedIn: 86_590 },
    { sidingId: 'S', runs: ['later'], plannedOut: 86_580, plannedIn: 86_700 },
  ] }];
  const exportDocument = () => context.timetableDocument({ line: 'L1', routes }, runs, sections, operations);
  const { errors } = exportDocument();
  assert.equal(errors.length, 2);
  assert.match(errors[0], /in.*out/);
  assert.match(errors[1], /later.*返回侧线/);
  runs[1].start = 86_451;
  operations[0].outings[1].plannedOut = 86_590;
  const result = exportDocument();
  assert.equal(result.errors.length, 0);
  assert.equal(result.document.operations[0].outings[0].tripIds.join(','), 'out,in');
  assert.equal(result.document.trips[0].startSeconds, 86_390);
  assert.equal(result.document.trips[0].stops[0].arrivalSeconds, null);
  assert.equal(result.document.trips[0].stops.at(-1).arrivalSeconds, 86_450);
  assert.equal(result.document.trips[1].stops[0].departureSeconds, 86_451);
  assert.equal(result.document.operations[0].outings[0].depotDepartureSeconds, 86_300);
  assert.equal(result.document.operations[0].outings[0].sidingReturnSeconds, 86_590);
});


test('second mark times round up by a quarter minute, including a day rollover', () => {
  const seconds = [0, 1, 15, 16, 30, 31, 45, 46, 86_399, 86_400, -16, null];
  assert.deepEqual(seconds.map(context.secondMarkTime), [0, 15, 15, 30, 30, 45, 45, 60, 86_400, 86_400, -15, null]);
});

test('depot movements follow the first departure and last arrival, and same-platform turns are suppressed', () => {
  const outbound = route('out', [stop('A'), stop('B')]);
  const inbound = route('in', [stop('B'), stop('A')]);
  const routes = [outbound, inbound];
  const runs = [run(outbound), { ...run(inbound), start: 28_920 }];
  const [section] = railSections(routes, []);
  const outing = { sidingId: 'S', runs: ['in', 'out'], plannedOut: 28_731, plannedIn: 29_101 };
  const operations = [{ number: 'U03', outings: [outing] }];
  const trains = sectionTrains(section, runs, routes, operations);
  assert.equal(trains[0].annotations.length, 1);
  assert.equal(trains[0].annotations[0].depot, 'out');
  assert.equal(trains[0].annotations[0].time, 28_731);
  assert.equal(trains[0].stops[trains[0].annotations[0].index].platformId, 'A1');
  assert.equal(trains[1].annotations.length, 1);
  assert.equal(trains[1].annotations[0].depot, 'in');
  assert.equal(trains[1].annotations[0].time, 29_101);
  assert.equal(trains[1].stops[trains[1].annotations[0].index].platformId, 'A1');
  for (const train of trains) {
    train.stops.forEach((stop, index) => { stop.row = train.direction ? train.stops.length - 1 - index : index; });
  }
  assert.equal(context.findTurns(trains).length, 0);
  outing.plannedIn = null;
  assert.equal(sectionTrains(section, runs, routes, operations)[1].annotations.length, 0);
});

test('distinct platforms at a same-direction junction qualify for a turn', () => {
  const outbound = route('out', [stop('A'), stop('B')]);
  const continuation = route('next', [stop('A'), stop('B', '2'), stop('C')]);
  const junction = route('junction', [stop('B', '2'), stop('C')]);
  const routes = [outbound, junction, continuation];
  const runs = [run(outbound), { ...run(junction), start: 28_920 }];
  const [section] = railSections(routes, []);
  const trains = sectionTrains(section, runs, routes, [{ number: 'U03', outings: [{ runs: ['out', 'junction'] }] }]);
  for (const train of trains) {
    train.stops.forEach((stop, index) => { stop.row = train.direction ? train.stops.length - 1 - index : index; });
  }
  assert.equal(context.findTurns(trains).length, 1);
});

test('a platform-changing turn is shown on both sides of a section boundary', () => {
  const outbound = route('out', [stop('A'), stop('B')]);
  const inbound = route('in', [stop('B', '2'), stop('C')]);
  const routes = [outbound, inbound];
  const runs = [run(outbound), { ...run(inbound), start: 28_920 }];
  const sections = railSections(routes, []);
  assert.equal(sections.length, 2);
  for (const section of sections) {
    const trains = sectionTrains(section, runs, routes, [{ number: 'U03', outings: [{ runs: ['out', 'in'] }] }]);
    for (const train of trains) {
      train.stops.forEach((stop, index) => { stop.row = train.direction ? train.stops.length - 1 - index : index; });
    }
    const turns = context.findTurns(trains, section.rows);
    assert.equal(turns.length, 1);
    assert.equal(turns[0].before.id, 'out');
    assert.equal(turns[0].after.id, 'in');
  }
});

test('external connections follow the route and the ordered duty', () => {
  const main = route('main', [stop('A'), stop('B'), stop('C')]);
  const branch = route('branch', [stop('B'), stop('D')]);
  const before = route('before', [stop('X'), stop('A')]);
  const routes = [main, branch, before];
  const runs = [run(main), { ...run(before), start: 28_680 }];
  const sections = railSections(routes, []);
  const mainSection = sections.find(section => section.rows.map(row => row.id).join(',') === 'A,B');
  const annotations = operations => sectionTrains(mainSection, runs, routes, operations)[0].annotations;
  const [exit] = annotations([]);
  assert.equal(exit.text, '继续驶出区间');
  assert.equal(exit.time, 28_860);
  const attached = annotations([{ number: '1', outings: [{ runs: ['main', 'before'] }] }]);
  assert.equal(attached.length, 2);
  assert.equal(attached[0].text, '外部接续自 before');
  assert.equal(attached[0].time, 28_800);
  const nextSection = sections.find(section => section.rows.map(row => row.id).join(',') === 'B,C');
  const [entry] = sectionTrains(nextSection, runs, routes, [])[0].annotations;
  assert.equal(entry.text, '从区间外接入');
});

test('batch departure formulas include the first run and deduplicate the daily cycle', () => {
  const parseTime = value => value.split(':').reduce((total, component) => total * 60 + Number(component), 0);
  assert.equal(context.parseBatchDepartures('08:00:00 + 5 * 00:05:00', parseTime).join(','),
    '28800,29100,29400,29700,30000,30300');
  assert.equal(context.parseBatchDepartures('00:05:00+1000*00:05:00', parseTime).length, 288);
  assert.equal(context.parseBatchDepartures('23:55:00+1*00:05:00', parseTime).join(','), '0,86100');
  assert.throws(() => context.parseBatchDepartures('08:00:00+1*00:00:00', parseTime), /大于零/);
});

test('batch number rules preserve fixed digits, skip occupied numbers and reject overflow', () => {
  assert.equal(context.batchNumbers('Lxxx', 2, new Set(['L001'])).join(','), 'L002,L003');
  assert.equal(context.batchNumbers('L1xx', 2, new Set(['L102'])).join(','), 'L101,L103');
  assert.throws(() => context.batchNumbers('L1xx', 100, new Set()), /可用编号不足/);
});

test('deadhead projection clips depot-only rails and preserves the time of entering the line', () => {
  vm.runInContext(fs.readFileSync(path.join(__dirname, '../../main/resources/timetable/deadheads.js'), 'utf8'), context);
  const edge = (id, from, to, millis, platformId) => ({ id, from, to, millis, platformId });
  const service = route('local', [stop('A'), stop('B')]);
  service.legs[0].edges = [
    edge('first', 'a', 'ab', 30_000),
    edge('second', 'ab', 'b', 30_000, 'B1'),
  ];
  const [section] = railSections([service], []);
  const movementPath = { edges: [edge('yard', 'siding', 'ab', 20_000), edge('second', 'ab', 'b', 30_000, 'B1')], millis: 50_000 };
  const movement = { kind: 'transfer', path: movementPath, start: 28_800 };
  const [projected] = context.projectDeadheads(section, [service], [movement]);
  assert.equal(projected.pieces.length, 1);
  assert.equal(projected.pieces[0].start, 28_820);
  assert.equal(projected.pieces[0].end, 28_850);
  assert.equal(projected.pieces[0].fromRow, 0.5);
  assert.equal(projected.pieces[0].toRow, 1);
  assert.equal(context.projectDeadheads(section, [service], [{ ...movement, endpointPlatform: 'B1' }]).length, 0);

  const reverse = { edges: [edge('second', 'b', 'ab', 30_000)], millis: 30_000 };
  const [returning] = context.projectDeadheads(section, [service], [{ ...movement, path: reverse }]);
  assert.equal(returning.pieces[0].fromRow, 1);
  assert.equal(returning.pieces[0].toRow, 0.5);
});

test('automatic duties reuse vehicles across selected routes with the required turnaround', () => {
  vm.runInContext(fs.readFileSync(path.join(__dirname, '../../main/resources/timetable/auto-assign.js'), 'utf8'), context);
  const outbound = route('local', [stop('A'), stop('B')]);
  const inbound = route('express', [stop('B'), stop('A')]);
  const trips = [
    { ...run(outbound), id: 'first', start: 0 },
    { ...run(outbound), id: 'overlap', start: 30 },
    { ...run(inbound), id: 'back', start: 70 },
    { ...run(outbound), id: 'again', start: 140 },
  ];
  const chains = context.minimumVehicleDuties(trips, 10);
  assert.equal(chains.length, 2);
  assert.equal(chains.map(chain => chain.map(trip => trip.id).join(',')).join('|'), 'first,back,again|overlap');
  assert.equal(context.minimumVehicleDuties(trips, 11).length, 4);
});

test('automatic duties enforce siding capacity against existing and proposed duties', () => {
  const depots = [{ id: 'yard', name: 'Yard', sidings: [
    { id: 'limited', name: 'Limited', cars: 5, vehicleLimit: 2 },
    { id: 'unlimited', name: 'Unlimited', cars: 5, vehicleLimit: -1 },
    { id: 'manual', name: 'Manual', cars: 5, vehicleLimit: 0 },
    { id: 'empty', name: 'Empty', cars: 0, vehicleLimit: -1 },
  ] }];
  const existing = [{ number: 'U00', formation: 'A00', depotId: 'yard', outings: [
    { sidingId: 'limited' }, { sidingId: 'limited' },
  ] }];
  const assign = (id, sidingId) => ({ number: 'U' + id, formation: 'A' + id, depotId: 'yard', sidingId });
  const [limited, unlimited] = depots[0].sidings;
  assert.equal(context.sidingOptionLabel({ ...unlimited, cars: 1 }), 'Unlimited · 出车不限');
  assert.equal(context.sidingOptionLabel({ ...limited, cars: 1 }, 1), 'Limited · 已分配 1/2 列');
  assert.doesNotThrow(() => context.checkAutoAssignments(
    [assign('01', 'unlimited'), assign('02', 'unlimited'), assign('03', 'unlimited')], depots, existing));
  assert.doesNotThrow(() => context.checkAutoAssignments([assign('01', 'limited'), assign('02', 'unlimited')], depots, existing));
  assert.throws(() => context.checkAutoAssignments([assign('01', 'limited'), assign('02', 'limited')], depots, existing), /超出出车上限/);
  for (const siding of ['manual', 'empty']) {
    assert.throws(() => context.checkAutoAssignments([assign('01', siding)], depots, existing), /没有可用/);
  }
});

test('automatic assignment catches a handoff that only works at the preset acceleration', async () => {
  const line = route('A-B', [stop('A'), stop('B')]);
  line.defaultAcceleration = 4;
  line.legs[0].edges = [
    { id: 'origin', from: '0', to: '1', length: 20, speed: 10 },
    { id: 'line', from: '1', to: '2', length: 100, speed: 20 },
  ];
  const first = { ...run(line), id: 'first', start: 0, useMotionTiming: true };
  const second = { ...run(route('B-A', [stop('B'), stop('A')])), id: 'second', start: 20 };
  assert.equal(context.minimumVehicleDuties([first, second], 10).length, 1);
  const assignment = { duty: [first, second], outings: [{ runs: ['first', 'second'] }], sidingId: 'slow',
    motion: { acceleration: 1, deceleration: 1, length: 0 } };
  await assert.rejects(context.checkAutomaticConnections(assignment, 10), /还差 10 秒/);
});

test('automatic return uses both real-time depot legs and a strict gap threshold', async () => {
  const isolated = vm.createContext({
    connectionTime: async (_depot, _siding, _platform, outbound) => ({ millis: outbound ? 400_000 : 300_000 }),
    newOuting: () => ({ runs: [] }),
  });
  vm.runInContext(fs.readFileSync(model, 'utf8'), isolated);
  vm.runInContext(fs.readFileSync(path.join(__dirname, '../../main/resources/timetable/auto-assign.js'), 'utf8'), isolated);
  const service = route('out', [stop('A'), stop('B')]);
  const first = { ...run(service), id: 'first', start: 85_000 };
  const second = { ...first, id: 'second', start: first.start + 60 + 2500 };
  const assignment = { duty: [first, second], depotId: 'D', sidingId: 'S' };
  assert.equal((await isolated.splitAutomaticOutings(assignment)).length, 1);
  second.start++;
  const split = await isolated.splitAutomaticOutings(assignment);
  assert.deepEqual(Array.from(split, outing => [outing.sidingId, ...outing.runs]), [['S', 'first'], ['S', 'second']]);
  isolated.connectionTime = async () => ({ millis: 1_000_000 });
  second.start = first.start + 60 + 6000;
  assert.equal((await isolated.splitAutomaticOutings(assignment)).length, 1);
  second.start++;
  assert.equal((await isolated.splitAutomaticOutings(assignment)).length, 2);
});

test('midnight wrapping splits the line at matching station positions', () => {
  const segments = (start, end) => {
    const pieces = [];
    context.forEachDaySegment(start, end, (a, b) => pieces.push([...a, ...b]));
    return pieces;
  };
  assert.deepEqual(segments([86_370, 0], [86_430, 2]), [[86_370, 0, 86_400, 1], [0, 1, 30, 2]]);
  assert.deepEqual(segments([-15, 3], [15, 3]), [[86_385, 3, 86_400, 3], [0, 3, 15, 3]]);
  assert.deepEqual(segments([86_400, 1], [86_400, 2]), [[0, 1, 0, 2]]);
  assert.deepEqual(segments([86_385, 2], [86_400, 4]), [[86_385, 2, 86_400, 4]]);
});

test('export rejects unreachable transfers and accepts departures delayed by a transfer', () => {
  const outbound = route('out', [stop('A'), stop('B')]);
  const inbound = route('in', [stop('C'), stop('A')]);
  const runs = [run(outbound), { ...run(inbound), start: 28_890 }];
  const outing = { sidingId: 'S', runs: ['out', 'in'], plannedOut: 28_640, plannedIn: 29_011,
    transfers: { paths: [], errors: [{ beforeId: 'out', error: '找不到路径' }] } };
  const operations = [{ number: 'U03', formation: 'A012', depotId: 'D', outings: [outing] }];
  const routes = [outbound, inbound];
  const document = () => context.timetableDocument({ line: 'L1', routes }, runs, railSections(routes, []), operations);
  assert.match(document().errors[0], /回送失败.*找不到路径/);
  outing.transfers = { errors: [], paths: [{ beforeId: 'out', path: { millis: 31_000 } }] };
  assert.equal(document().errors.length, 0);
  assert.equal(document().document.operations[0].outings[0].depotDepartureSeconds, 28_640);
});

test('siding-aware preview and submission agree for four-minute service with unequal turnbacks', async () => {
  const eastUp = stop('East', 'up'), eastDown = stop('East', 'down');
  const westUp = stop('West', 'up'), westDown = stop('West', 'down');
  const up = route('up', [eastUp, westUp]);
  const down = route('down', [westDown, eastDown]);
  up.legs[0].millis = down.legs[0].millis = 64_000;
  const runs = Array.from({ length: 720 }, (_, index) => ({
    ...run(index % 2 ? down : up), id: String(index), start: 28_800 + index * 120,
  }));
  const isolated = vm.createContext({
    transferPath: async from => ({ millis: from === eastDown.platformId ? 63_265 : 47_837 }),
  });
  vm.runInContext(fs.readFileSync(model, 'utf8'), isolated);
  vm.runInContext(fs.readFileSync(path.join(__dirname, '../../main/resources/timetable/auto-assign.js'), 'utf8'), isolated);
  assert.equal(isolated.minimumVehicleDuties(runs, 0).length, 1);
  const duties = await isolated.sidingVehicleDuties(runs, { id: 'siding' }, 0);
  assert.equal(duties.length, 2);
  assert.equal(new Set(duties.flat().map(run => run.id)).size, runs.length);
  for (const duty of duties) {
    await isolated.checkAutomaticConnections({
      duty, sidingId: 'siding', outings: [{ runs: duty.map(run => run.id) }],
    }, 0);
  }
});

test('station occupancy uses actual passing intervals and detects only same-platform overlaps', () => {
  const board = path.join(__dirname, '../../main/resources/timetable/occupancy/board.js');
  const occupancyContext = vm.createContext({ $: () => ({}) });
  vm.runInContext(fs.readFileSync(model, 'utf8'), occupancyContext);
  vm.runInContext(fs.readFileSync(board, 'utf8'), occupancyContext);
  const platform = stop('B');
  const express = route('express', [stop('A'), stop('C')], [[{
    ...platform, millis: 30_000, enterMillis: 29_000, exitMillis: 31_000,
  }]]);
  const local = route('local', [stop('A'), { ...platform, dwellMillis: 20_000 }, stop('C')]);
  const another = route('other', [stop('A'), { ...stop('B', '2'), dwellMillis: 20_000 }, stop('C')]);
  const trains = [
    { ...run(express), start: 86_390 },
    { ...run(local), start: 86_350 },
    { ...run(another), start: 86_350 },
  ];
  const entries = occupancyContext.platformOccupancies(trains, []).filter(entry => entry.visit.stationId === 'B');
  const [overlap, ...rest] = occupancyContext.occupancyConflicts(entries);
  assert.equal(rest.length, 0);
  assert.equal(overlap.first.run.id, 'local');
  assert.equal(overlap.second.visit.kind, 'Pass');
  assert.deepEqual([overlap.start, overlap.end], [86_419, 86_421]);
  express.legs[0].passes[0].platformId = null;
  assert.equal(occupancyContext.occupancyConflicts(occupancyContext.platformOccupancies(trains, []).filter(entry => entry.visit.stationId === 'B')).length, 0);
});

test('disconnected routes stay selectable without creating track links', () => {
  const valid = route('valid', [stop('A'), stop('B'), stop('C')]);
  const invalid = { ...route('invalid', [stop('A'), stop('C')]), error: '无路径' };
  const sections = railSections([valid, invalid], []);
  assert.deepEqual(Array.from(sections, section => section.id), [
    railSections([valid], [])[0].id, 'invalid-routes',
  ]);
  assert.deepEqual(Array.from(sections[1].routes), ['invalid']);
});

test('same-platform turns stay contiguous and offer paired moves only when a solo move cannot connect', async () => {
  const board = path.join(__dirname, '../../main/resources/timetable/occupancy/board.js');
  const origin = stop('B');
  origin.platforms.push(stop('B', '2').platforms[0], stop('B', '3').platforms[0]);
  const before = run(route('before', [stop('A'), origin]));
  const after = { ...run(route('after', [origin, stop('C')])), start: before.start + 180 };
  const routes = new Map([[before.id, before.route], [after.id, after.route]]);
  const occupancyContext = vm.createContext({
    $: () => ({}),
    unavailableRuns: new Set(),
    routeWithPlatforms: async (id, platforms) => ({ ...routes.get(id), stops: routes.get(id).stops.map((point, index) => ({
      ...point, platformId: platforms[index],
    })) }),
    transferPath: async from => {
      if (from === 'B3') throw Error('no connection');
      return { millis: 30_000 };
    },
  });
  vm.runInContext(fs.readFileSync(model, 'utf8'), occupancyContext);
  vm.runInContext(fs.readFileSync(board, 'utf8'), occupancyContext);
  const entries = occupancyContext.platformOccupancies([before, after], [{ outings: [{ runs: [before.id, after.id] }] }]);
  const turn = entries.filter(entry => entry.visit.stationId === 'B');
  assert.equal(turn.length, 2);
  const [arrival, departure] = turn;
  assert.ok(Math.abs(arrival.end - arrival.start - 8.4) < 1e-8);
  assert.equal(arrival.end, departure.start);
  assert.equal(departure.end, after.start);
  assert.equal(arrival.connection, departure.connection);

  const solo = await occupancyContext.occupancyChoice(arrival, 'B2');
  assert.equal(solo.routes.length, 1);
  assert.equal(solo.routes[0][1].stops.at(-1).platformId, 'B2');
  const paired = await occupancyContext.occupancyChoice(arrival, 'B3');
  assert.equal(paired.routes.length, 2);
  assert.equal(paired.routes[0][1].stops.at(-1).platformId, 'B3');
  assert.equal(paired.routes[1][1].stops[0].platformId, 'B3');
  assert.equal(before.route.stops.at(-1).platformId, 'B1');
  assert.equal(after.route.stops[0].platformId, 'B1');
});

test('turnback occupancy starts at transfer arrival and shifts all stops if the next trip leaves late', () => {
  const board = path.join(__dirname, '../../main/resources/timetable/occupancy/board.js');
  const occupancyContext = vm.createContext({ $: () => ({}) });
  vm.runInContext(fs.readFileSync(model, 'utf8'), occupancyContext);
  vm.runInContext(fs.readFileSync(board, 'utf8'), occupancyContext);
  const before = run(route('before', [stop('A'), stop('B')]));
  const after = run(route('after', [{ ...stop('B', '2'), dwellMillis: 20_000 }, stop('C'), stop('D')]));
  const transfer = { beforeId: before.id, afterId: after.id, fromPlatformId: 'B1', toPlatformId: 'B2',
    millis: 60_000, originDwellMillis: 10_000 };
  const operations = [{ outings: [{ runs: [before.id, after.id], transfers: { paths: [transfer] } }] }];
  for (const [plannedDeparture, expectedDeparture] of [[28_900, 28_920], [28_970, 28_970]]) {
    after.start = plannedDeparture;
    const entries = occupancyContext.platformOccupancies([before, after], operations);
    assert.equal(entries.find(entry => entry.visit.platformId === 'B1').end, 28_870);
    const origin = entries.find(entry => entry.visit.platformId === 'B2');
    assert.equal(origin.start, 28_900);
    assert.equal(origin.end, expectedDeparture);
    assert.equal(entries.find(entry => entry.visit.stationId === 'C').start, expectedDeparture + 60);
    assert.equal(after.start, plannedDeparture);
  }
});

test('full-line occupancy orders stations once across both directions and branch sections', () => {
  const board = path.join(__dirname, '../../main/resources/timetable/occupancy/board.js');
  const occupancyContext = vm.createContext({ $: () => ({}) });
  vm.runInContext(fs.readFileSync(model, 'utf8'), occupancyContext);
  vm.runInContext(fs.readFileSync(board, 'utf8'), occupancyContext);
  const routes = [
    route('main', ['A', 'B', 'C', 'D'].map(name => stop(name))),
    route('reverse', ['D', 'C', 'B', 'A'].map(name => stop(name))),
    route('branch', ['A', 'B', 'E'].map(name => stop(name))),
  ];
  const ordered = occupancyContext.orderedOccupancyStations(routes, railSections(routes, []));
  assert.deepEqual(Array.from(ordered, station => station.id), ['A', 'B', 'C', 'D', 'E']);
});

test('an occupancy preview segment resolves to the section that contains the clicked part of a run', () => {
  const preview = path.join(__dirname, '../../main/resources/timetable/occupancy/diagram.js');
  const elements = new Map();
  const previewContext = vm.createContext({ bindSafariPinch() {}, $: id => {
    if (!elements.has(id)) elements.set(id, { getContext: () => ({}), addEventListener() {} });
    return elements.get(id);
  } });
  vm.runInContext(fs.readFileSync(model, 'utf8'), previewContext);
  vm.runInContext(fs.readFileSync(preview, 'utf8'), previewContext);
  const line = route('through', ['A', 'B', 'C'].map(name => stop(name)));
  const trip = { ...run(line), start: 86_390 };
  const sections = [{ rows: line.stops.slice(0, 2) }, { rows: line.stops.slice(1).toReversed() }]
    .map(section => ({ rows: section.rows.map(stop => ({ id: stop.stationId, tracks: stop.platforms })) }));
  const segments = previewContext.occupancyRunSegments([trip], new Map([['A', 0], ['B', 1], ['C', 2]]));
  const [first, last] = segments;
  assert.equal(first.first.time, 86_390);
  assert.equal(last.last.time, 86_510);
  assert.equal(previewContext.occupancyDiagramDestination(sections, [line], first, 1).index, 0);
  assert.equal(previewContext.occupancyDiagramDestination(sections, [line], last, 0).index, 1);
});

test('occupancy zoom keeps pointer time fixed and clamps to the full timetable', () => {
  const board = path.join(__dirname, '../../main/resources/timetable/occupancy/board.js');
  const occupancyContext = vm.createContext({ $: () => ({}) });
  vm.runInContext(fs.readFileSync(model, 'utf8'), occupancyContext);
  vm.runInContext(fs.readFileSync(board, 'utf8'), occupancyContext);
  const zoom = occupancyContext.occupancyRange;
  const anchored = zoom(28_800, 7_200, 86_400, 0.6, 0.25);
  assert.equal(anchored.start + anchored.span * 0.25, 30_600);
  const full = zoom(28_800, 7_200, 90_000, Infinity);
  assert.equal(full.start, 0);
  assert.equal(full.span, 90_000);
  assert.equal(zoom(89_900, 300, 90_000, 0.1).start, 89_700);
});

test('occupancy copies its own selection and shares the graph clipboard format in both directions', async () => {
  const resources = path.join(__dirname, '../../main/resources/timetable');
  const listeners = {};
  const elements = new Map([['occupancy-view', { hidden: false }]]);
  const line = route('line', [stop('A'), stop('B')]);
  const first = { ...run(line), id: 'first', name: 'A01' };
  const second = { ...run(line), id: 'second', name: 'A02', start: 29_100 };
  const editor = { data: { routes: [line] }, runs: [first, second], selection: new Set([first.id]), active: first.id };
  let pasted;
  const clipboardContext = vm.createContext({
    editor, message: {}, requireRoutable() {}, newRunId: () => 'copy',
    receive: runs => { pasted = runs; },
    document: { addEventListener: (type, listener) => { listeners[type] = listener; }, querySelector: () => null },
    window: { getSelection: () => '' },
    $: id => {
      if (!elements.has(id)) elements.set(id, {});
      return elements.get(id);
    },
  });
  for (const file of ['graph-model.js', 'occupancy/board.js', 'timetable-tools.js']) {
    vm.runInContext(fs.readFileSync(path.join(resources, file), 'utf8'), clipboardContext);
  }
  vm.runInContext('openPasteTrains = receive', clipboardContext);
  let text;
  const event = { target: {}, preventDefault() {}, clipboardData: {
    setData: (_, value) => { text = value; }, getData: () => text,
  } };
  clipboardContext.selectOccupancyRuns([second.id]);
  listeners.copy(event);
  assert.equal(JSON.parse(text).trips[0].name, 'A02');
  elements.get('occupancy-view').hidden = true;
  await listeners.paste(event);
  assert.equal(pasted[0].name, 'A02');
  listeners.copy(event);
  assert.equal(JSON.parse(text).trips[0].name, 'A01');
  elements.get('occupancy-view').hidden = false;
  await listeners.paste(event);
  assert.equal(pasted[0].name, 'A01');
});
