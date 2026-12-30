(() => {
    const api = acquireVsCodeApi();
    const $ = id => document.getElementById(id);
    const elements = new Map(), results = new Map(), awaiting = new Set(), playing = new Map();
    const viewport = $('viewport'), world = $('world');
    let boards = [], defaults = {}, selected = null, zoom = 1, panX = 0, panY = 0;
    let tool = 'select', space = false, drag = null, initialized = false, scope;
    const clamp = (value, min, max) => Math.max(min, Math.min(max, value));
    const boardById = id => boards.find(board => board.id === id);
    const scenarioName = value => ({ snapshot: 'Snapshot', moving: 'In service', arrived: 'At station', left: 'Left doors', right: 'Right doors', both: 'Both doors' })[value] || 'Snapshot';
    const post = (type, fields = {}) => api.postMessage({ type, ...fields });

    function sync() { post('boards', { boards }); }

    function position() {
        for (const board of boards) {
            const el = elements.get(board.id);
            if (!el) continue;
            el.style.left = (panX + board.x * zoom) + 'px';
            el.style.top = (panY + board.y * zoom - 25) + 'px';
            el.style.width = Math.max(1, board.width * zoom) + 'px';
            el.style.height = (board.height * zoom + 25) + 'px';
        }
        const spacing = Math.max(12, zoom * 80);
        viewport.style.backgroundSize = spacing + 'px ' + spacing + 'px';
        viewport.style.backgroundPosition = (panX % spacing) + 'px ' + (panY % spacing) + 'px';
        $('zoom-value').textContent = Math.round(zoom * 100) + '%';
    }

    function fit() {
        if (!boards.length) { zoom = 1; panX = viewport.clientWidth / 2; panY = viewport.clientHeight / 2; position(); return; }
        const minX = Math.min(...boards.map(b => b.x)), minY = Math.min(...boards.map(b => b.y));
        const maxX = Math.max(...boards.map(b => b.x + b.width)), maxY = Math.max(...boards.map(b => b.y + b.height));
        const width = Math.max(1, viewport.clientWidth - 68), height = Math.max(1, viewport.clientHeight - 92);
        zoom = clamp(Math.min(width / Math.max(1, maxX - minX), height / Math.max(1, maxY - minY), 1), .025, 4);
        panX = (viewport.clientWidth - (maxX - minX) * zoom) / 2 - minX * zoom;
        panY = (viewport.clientHeight - (maxY - minY) * zoom) / 2 - minY * zoom + 12;
        position();
    }

    function zoomAt(next, x = viewport.clientWidth / 2, y = viewport.clientHeight / 2) {
        next = clamp(next, .025, 4);
        panX = x - (x - panX) * next / zoom;
        panY = y - (y - panY) * next / zoom;
        zoom = next;
        position();
    }

    function focusBoard(board) {
        panX = (viewport.clientWidth - board.width * zoom) / 2 - board.x * zoom;
        panY = (viewport.clientHeight - board.height * zoom) / 2 - board.y * zoom + 12;
        position();
    }

    function makeBoard(board) {
        const element = document.createElement('div');
        element.className = 'artboard';
        element.dataset.id = board.id;
        element.tabIndex = 0;
        element.setAttribute('role', 'button');
        const label = document.createElement('div');
        label.className = 'artboard-label';
        const name = document.createElement('span');
        name.className = 'label-name';
        const size = document.createElement('span');
        size.className = 'label-size';
        label.append(name, size);
        const screen = document.createElement('div');
        screen.className = 'screen';
        const image = document.createElement('img');
        image.alt = '';
        image.hidden = true;
        const message = document.createElement('div');
        message.className = 'screen-message';
        message.textContent = 'Rendering…';
        screen.append(image, message);
        element.append(label, screen);
        element.addEventListener('focus', () => { if (!drag) select(board.id); });
        element.addEventListener('keydown', event => { if (event.key === 'Enter') select(board.id); });
        world.append(element);
        elements.set(board.id, element);
        return element;
    }

    function updateScreen(id) {
        const el = elements.get(id), result = results.get(id);
        if (!el) return;
        const image = el.querySelector('img'), message = el.querySelector('.screen-message');
        if (result?.type === 'image') {
            if (image.src !== result.data) image.src = result.data;
            image.hidden = false;
            message.hidden = true;
        } else {
            message.hidden = false;
            message.classList.toggle('error', result?.type === 'error');
            message.textContent = result?.type === 'error' ? 'Preview error · see properties' : 'Rendering…';
        }
    }

    function renderBoards() {
        const live = new Set(boards.map(board => board.id));
        for (const [id, el] of elements) {
            if (!live.has(id)) { el.remove(); elements.delete(id); results.delete(id); awaiting.delete(id); playing.delete(id); }
        }
        for (const board of boards) {
            const el = elements.get(board.id) || makeBoard(board);
            el.querySelector('.label-name').textContent = board.name || 'Untitled';
            el.querySelector('.label-size').textContent = board.width + ' × ' + board.height;
            el.setAttribute('aria-label', board.name + ', ' + board.width + ' by ' + board.height);
            el.classList.toggle('selected', board.id === selected);
            el.setAttribute('aria-pressed', String(board.id === selected));
            updateScreen(board.id);
        }
        $('empty').hidden = boards.length > 0;
        position();
    }

    function renderList() {
        const list = $('board-list');
        list.replaceChildren();
        $('count').textContent = boards.length;
        for (const board of boards) {
            const row = document.createElement('button');
            row.className = 'layer-row' + (board.id === selected ? ' selected' : '');
            row.setAttribute('aria-pressed', String(board.id === selected));
            const icon = document.createElement('span');
            icon.className = 'layer-symbol';
            const info = document.createElement('span');
            info.className = 'layer-info';
            const name = document.createElement('span'), meta = document.createElement('span');
            name.className = 'layer-name';
            name.textContent = board.name || 'Untitled';
            meta.className = 'layer-meta';
            meta.textContent = scenarioName(board.scenario);
            info.append(name, meta);
            row.append(icon, info);
            row.onclick = () => select(board.id);
            row.ondblclick = () => focusBoard(board);
            list.append(row);
        }
    }

    function playbackTime(board, now = performance.now()) {
        const clock = playing.get(board.id);
        return clock ? (clock.startTime + (now - clock.startedAt) / 1000) % 120 : board.time;
    }

    function updateStatus() {
        const board = boardById(selected);
        const result = board && results.get(board.id);
        $('selection-status').textContent = board ? board.name + '  /  ' + board.width + ' × ' + board.height + ' px' : 'No artboard selected';
        const errors = boards.filter(b => results.get(b.id)?.type === 'error').length;
        const loading = [...awaiting].filter(id => !playing.has(id) || results.get(id)?.type !== 'image').length;
        $('render-status').textContent = loading ? 'Rendering ' + loading : errors ? errors + ' preview error' + (errors === 1 ? '' : 's') : playing.size ? 'Playing ' + playing.size : boards.length ? 'Previews ready' : '';
        const status = $('board-status');
        status.classList.toggle('error', result?.type === 'error');
        status.textContent = result?.type === 'error' ? result.message : board && playing.has(board.id) && result?.type === 'image' ? 'Playing in real time' : board && awaiting.has(board.id) ? 'Updating preview…' : result?.type === 'image' ? 'Rendered with MTR UI' : '';
    }

    function updateTime() {
        const board = boardById(selected);
        if (!board) return;
        const time = playbackTime(board);
        $('time').value = time;
        $('time-display').textContent = time.toFixed(1) + ' s';
        $('play').textContent = playing.has(board.id) ? 'Ⅱ Pause' : '▶ Play';
    }

    function renderProperties() {
        const board = boardById(selected);
        $('properties').hidden = !board;
        $('no-selection').hidden = !!board;
        if (!board) return updateStatus();
        document.querySelectorAll('[data-field]').forEach(input => {
            if (document.activeElement !== input) input.value = board[input.dataset.field];
        });
        updateTime();
        updateStatus();
    }

    function render() { renderBoards(); renderList(); renderProperties(); }

    function select(id) {
        if (selected === id) return;
        if (document.activeElement?.matches('[data-field]')) document.activeElement.blur();
        selected = id;
        render();
    }

    function patch(id, values, needsRender = true) {
        const board = boardById(id);
        if (!board) return;
        const dirty = needsRender && Object.keys(values).some(key => board[key] !== values[key]);
        Object.assign(board, values);
        if (dirty) awaiting.add(id);
        render();
        sync();
    }

    function add(copy) {
        if (boards.length >= 64 || !defaults.entry) return;
        const original = copy || defaults;
        const width = original.width || 1200, height = original.height || 300;
        const next = { ...original, id: crypto.randomUUID(), name: copy ? (copy.name || 'Untitled') + ' copy' : 'Artboard ' + (boards.length + 1),
            width, height, x: copy ? copy.x + copy.width + 100 : 0,
            y: copy ? copy.y : boards.length ? Math.max(...boards.map(b => b.y + b.height)) + 100 : 0,
            scenario: original.scenario || 'snapshot', time: original.time || 0, snapshotPath: original.snapshotPath || '' };
        boards.push(next);
        selected = next.id;
        awaiting.add(next.id);
        render();
        fit();
        sync();
    }

    function remove() {
        if (!selected) return;
        boards = boards.filter(board => board.id !== selected);
        selected = boards[0]?.id || null;
        render();
        sync();
    }

    function setTool(next) {
        tool = next;
        $('select-tool').classList.toggle('active', tool === 'select');
        $('pan-tool').classList.toggle('active', tool === 'pan');
        viewport.classList.toggle('pan', tool === 'pan' || space);
    }

    viewport.addEventListener('wheel', event => {
        event.preventDefault();
        const bounds = viewport.getBoundingClientRect();
        if (event.shiftKey) { panX -= event.deltaY || event.deltaX; position(); }
        else zoomAt(zoom * Math.exp(-event.deltaY * .0025), event.clientX - bounds.left, event.clientY - bounds.top);
    }, { passive: false });

    viewport.addEventListener('pointerdown', event => {
        if (event.button !== 0 && event.button !== 1) return;
        const element = event.target.closest('.artboard');
        const pan = space || tool === 'pan' || event.button === 1 || !element;
        if (!pan) {
            select(element.dataset.id);
            const board = boardById(selected);
            drag = { id: board.id, x: board.x, y: board.y, startX: event.clientX, startY: event.clientY, moved: false };
        } else {
            drag = { x: panX, y: panY, startX: event.clientX, startY: event.clientY, moved: false };
        }
        viewport.setPointerCapture(event.pointerId);
        viewport.classList.add('dragging');
        event.preventDefault();
    });

    viewport.addEventListener('pointermove', event => {
        if (!drag) return;
        const dx = event.clientX - drag.startX, dy = event.clientY - drag.startY;
        if (Math.abs(dx) + Math.abs(dy) > 3) drag.moved = true;
        if (!drag.moved) return;
        if (drag.id) {
            const board = boardById(drag.id);
            if (!board) return;
            board.x = clamp(Math.round(drag.x + dx / zoom), -100000, 100000);
            board.y = clamp(Math.round(drag.y + dy / zoom), -100000, 100000);
            $('x').value = board.x;
            $('y').value = board.y;
        } else {
            panX = drag.x + dx;
            panY = drag.y + dy;
        }
        position();
    });

    function endDrag() {
        if (!drag) return;
        if (drag.id && drag.moved) sync();
        else if (!drag.id && !drag.moved && !space && tool === 'select') select(null);
        drag = null;
        viewport.classList.remove('dragging');
    }
    viewport.addEventListener('pointerup', endDrag);
    viewport.addEventListener('pointercancel', endDrag);
    viewport.addEventListener('lostpointercapture', endDrag);

    document.querySelectorAll('[data-field]').forEach(input => {
        input.addEventListener('change', () => {
            const field = input.dataset.field, board = boardById(selected);
            if (!board) return;
            let value = input.value;
            if (input.type === 'number') {
                const parsed = Number(value);
                value = Number.isFinite(parsed) ? Math.round(parsed) : board[field];
                value = ['width', 'height'].includes(field) ? clamp(value, 1, Math.min(4096, Math.floor(4194304 / board[field === 'width' ? 'height' : 'width']))) : clamp(value, -100000, 100000);
            }
            input.value = value;
            patch(selected, { [field]: value }, !['name', 'x', 'y'].includes(field));
        });
    });

    $('add').onclick = $('add-layer').onclick = $('empty-add').onclick = () => add();
    $('duplicate').onclick = () => add(boardById(selected));
    $('delete').onclick = remove;
    $('fit').onclick = fit;
    $('zoom-in').onclick = () => zoomAt(zoom * 1.25);
    $('zoom-out').onclick = () => zoomAt(zoom / 1.25);
    $('zoom-value').onclick = () => zoomAt(1);
    $('select-tool').onclick = () => setTool('select');
    $('pan-tool').onclick = () => setTool('pan');
    $('refresh').onclick = () => { boards.forEach(board => awaiting.add(board.id)); updateStatus(); post('refresh'); };
    $('choose-entry').onclick = () => post('chooseEntry', { id: selected });
    $('choose-snapshot').onclick = () => post('chooseSnapshot', { id: selected });
    $('open-source').onclick = () => post('openSource', { id: selected });
    $('time').oninput = event => {
        const board = boardById(selected);
        if (!board) return;
        playing.delete(board.id);
        patch(board.id, { time: Number(event.target.value) });
    };
    $('reset-time').onclick = () => { playing.delete(selected); patch(selected, { time: 0 }); };
    $('play').onclick = () => {
        const board = boardById(selected);
        if (!board) return;
        if (playing.has(board.id)) {
            const time = playbackTime(board);
            playing.delete(board.id);
            patch(board.id, { time: Math.round(time * 1000) / 1000 });
        } else {
            playing.set(board.id, { startTime: board.time, startedAt: performance.now() });
            updateTime();
            updateStatus();
        }
    };

    // Stay on the wall clock even when the Java worker has to skip frames.
    // Each artboard has at most one requested frame awaiting its result.
    setInterval(() => {
        if (!playing.size || document.visibilityState === 'hidden') return;
        const now = performance.now();
        const frames = [];
        for (const id of playing.keys()) {
            const board = boardById(id);
            if (!board || awaiting.has(id)) continue;
            board.time = Math.round(playbackTime(board, now) * 1000) / 1000;
            awaiting.add(id);
            frames.push({ id, time: board.time });
        }
        updateTime();
        if (frames.length) {
            updateStatus();
            post('playback', { frames });
        }
    }, 34);

    function toggleSidebar(id, narrow) {
        const sidebar = $(id);
        if (window.innerWidth <= narrow) sidebar.classList.toggle('shown');
        else sidebar.hidden = !sidebar.hidden;
    }
    $('toggle-layers').onclick = () => toggleSidebar('layers', 820);
    $('toggle-inspector').onclick = $('close-inspector').onclick = () => toggleSidebar('inspector', 570);

    document.addEventListener('keydown', event => {
        if (event.target.matches('input, textarea, select') || event.target.isContentEditable) return;
        if (event.code === 'Space') { space = true; viewport.classList.add('pan'); event.preventDefault(); }
        else if (event.key.toLowerCase() === 'a' && !event.metaKey && !event.ctrlKey) add();
        else if (event.key.toLowerCase() === 'f') fit();
        else if (event.key.toLowerCase() === 'v') setTool('select');
        else if (event.key.toLowerCase() === 'h') setTool('pan');
        else if (event.key.toLowerCase() === 'd' && (event.metaKey || event.ctrlKey)) { event.preventDefault(); if (selected) add(boardById(selected)); }
        else if (event.key === 'Delete' || event.key === 'Backspace') { event.preventDefault(); remove(); }
        else if (event.key === 'Escape') select(null);
    });
    document.addEventListener('keyup', event => { if (event.code === 'Space') { space = false; viewport.classList.toggle('pan', tool === 'pan'); } });
    window.addEventListener('blur', () => { space = false; viewport.classList.toggle('pan', tool === 'pan'); endDrag(); });

    window.addEventListener('message', event => {
        const message = event.data;
        if (message.type === 'state') {
            if (scope !== message.scope) {
                initialized = false;
                scope = message.scope;
                playing.clear();
                awaiting.clear();
                results.clear();
            }
            boards = message.boards;
            defaults = message.defaults;
            if (!boardById(selected)) selected = boards[0]?.id || null;
            for (const board of boards) if (!results.has(board.id)) awaiting.add(board.id);
            render();
            if (!initialized) { initialized = true; requestAnimationFrame(fit); }
        } else if (message.type === 'image' || message.type === 'error' || message.type === 'unchanged') {
            if (!boardById(message.id)) return;
            if (message.type !== 'unchanged') results.set(message.id, message);
            awaiting.delete(message.id);
            if (message.type === 'error') playing.delete(message.id);
            if (message.type !== 'unchanged') updateScreen(message.id);
            updateTime();
            updateStatus();
        } else if (message.type === 'field') patch(message.id, { [message.field]: message.value });
    });
    post('ready');
})();
