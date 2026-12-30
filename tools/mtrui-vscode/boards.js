const crypto = require('crypto');

const SCENARIOS = ['snapshot', 'moving', 'arrived', 'left', 'right', 'both'];
const MAX_BOARDS = 64;
const number = (value, fallback, min, max) => Number.isFinite(value) ? Math.min(max, Math.max(min, value)) : fallback;

function normalizeBoard(value, defaults = {}) {
    const text = (key, fallback, limit) => typeof value[key] === 'string' ? value[key].slice(0, limit) : fallback;
    const width = Math.round(number(value.width, defaults.width || 1200, 1, 4096));
    const height = Math.round(number(value.height, defaults.height || 300, 1, Math.min(4096, Math.floor(4194304 / width))));
    return {
        id: typeof value.id === 'string' && /^[\w-]{1,80}$/.test(value.id) ? value.id : crypto.randomUUID(),
        name: text('name', defaults.name || 'Artboard', 120),
        entry: text('entry', defaults.entry || '', 1024),
        width, height,
        x: number(value.x, 0, -100000, 100000), y: number(value.y, 0, -100000, 100000),
        snapshotPath: text('snapshotPath', defaults.snapshotPath || '', 4096),
        scenario: SCENARIOS.includes(value.scenario) ? value.scenario : 'snapshot',
        time: number(value.time, 0, 0, 120)
    };
}

function normalizeBoards(values, defaults) {
    if (!Array.isArray(values)) return [];
    const seen = new Set();
    return values.slice(0, MAX_BOARDS).filter(value => value && typeof value === 'object').map(value => normalizeBoard(value, defaults)).filter(board => {
        if (seen.has(board.id)) return false;
        seen.add(board.id);
        return true;
    });
}

function renderKey(board) {
    return JSON.stringify([board.entry, board.width, board.height, board.snapshotPath, board.scenario, board.time]);
}

function applyScenario(value, board) {
    const millis = Math.round(board.time * 1000);
    value.clock = { ...(value.clock || {}), seconds: Math.floor(board.time), millis };
    const { scenario } = board;
    if (scenario === 'snapshot') {
        if (value.status?.atStation) value.status.stationMillis = millis;
        if (value.vehicle?.status?.atStation) value.vehicle.status.stationMillis = millis;
        return value;
    }
    const original = value.status || value.vehicle?.status || {};
    const atStation = scenario !== 'moving';
    const doorLeftOpen = scenario === 'left' || scenario === 'both';
    const doorRightOpen = scenario === 'right' || scenario === 'both';
    const status = { ...original, atStation, doorLeftOpen, doorRightOpen, doorsOpen: doorLeftOpen || doorRightOpen,
        speed: atStation ? 0 : Math.max(1, Number(original.speed) || 0), onRoute: true, stationMillis: atStation ? millis : 0 };
    value.status = status;
    if (value.vehicle?.status) value.vehicle.status = { ...value.vehicle.status, ...status };
    return value;
}

module.exports = { MAX_BOARDS, normalizeBoard, normalizeBoards, renderKey, applyScenario };
