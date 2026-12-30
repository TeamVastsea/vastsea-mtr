const vscode = require('vscode');
const fs = require('fs');
const path = require('path');
const os = require('os');
const { spawn } = require('child_process');
const readline = require('readline');
const { MAX_BOARDS, normalizeBoard, normalizeBoards, renderKey, applyScenario } = require('./boards');

class Backend {
    constructor(java, jar, output) {
        this.pending = new Map();
        this.nextId = 0;
        this.key = java + '\0' + jar;
        this.process = spawn(java, ['-Djava.awt.headless=true', '-cp', jar, 'org.mtr.mod.ui.UiTool', 'serve'], { stdio: ['pipe', 'pipe', 'pipe'] });
        this.process.stderr.on('data', data => output.append(data.toString()));
        readline.createInterface({ input: this.process.stdout }).on('line', line => {
            try {
                const result = JSON.parse(line);
                const pending = this.pending.get(result.id);
                if (pending) {
                    this.pending.delete(result.id);
                    clearTimeout(pending.timeout);
                    pending.resolve(result);
                }
            } catch (error) {
                output.appendLine(line);
            }
        });
        this.process.on('error', error => this.fail(error));
        this.process.on('exit', code => this.fail(new Error('MTR UI backend exited (' + code + ')')));
        this.process.stdin.on('error', error => this.fail(error));
    }
    fail(error) {
        this.closed = true;
        for (const pending of this.pending.values()) {
            clearTimeout(pending.timeout);
            pending.reject(error);
        }
        this.pending.clear();
    }
    request(request) {
        const id = ++this.nextId;
        return new Promise((resolve, reject) => {
            if (this.closed) return reject(new Error('MTR UI backend is closed'));
            const timeout = setTimeout(() => {
                this.fail(new Error('MTR UI backend request timed out'));
                this.process.kill();
            }, 30000);
            this.pending.set(id, { resolve, reject, timeout });
            this.process.stdin.write(JSON.stringify({ ...request, id }) + '\n', error => {
                if (error) {
                    clearTimeout(timeout);
                    this.pending.delete(id);
                    reject(error);
                }
            });
        });
    }
    dispose() {
        this.fail(new Error('MTR UI backend restarted'));
        if (!this.process.killed) this.process.kill();
    }
}

function activate(context) {
    const diagnostics = vscode.languages.createDiagnosticCollection('mtrui');
    const output = vscode.window.createOutputChannel('MTR UI');
    const defaultFixture = path.join(context.extensionPath, 'test-fixtures', 'demo.json');
    let backend, panel, activeDocument, timer, boardScope, defaults, boards = [], ready = false;
    let rendering = false, generation = 0, previewRevision = 0;
    const pendingBoards = new Set();
    const rendered = new Map();
    const checkTimers = new Map(), documentVersions = new Map(), diagnosticOwners = new Map();

    function workspacePath(document) {
        return vscode.workspace.getWorkspaceFolder(document.uri)?.uri.fsPath || path.dirname(document.uri.fsPath);
    }

    function absolute(value, root) {
        if (!value) return '';
        return path.resolve(root, value.startsWith('~/') ? path.join(os.homedir(), value.substring(2)) : value);
    }

    function detectAssets(document) {
        let dir = path.dirname(document.uri.fsPath);
        while (true) {
            if (path.basename(dir) === 'assets') return dir;
            const parent = path.dirname(dir);
            if (parent === dir) throw new Error('Set mtrui.assetsRoot or open a .mtrui file inside a resource pack assets directory.');
            dir = parent;
        }
    }

    function resourceId(root, file) {
        const relative = path.relative(root, file).split(path.sep);
        if (relative.length < 2 || relative[0] === '..' || path.isAbsolute(path.relative(root, file))) return null;
        return relative.shift() + ':' + relative.join('/');
    }

    function sourceModules(config, workspace) {
        return Object.entries(config.get('sourceRoots', {})).map(([prefix, directory]) => {
            if (!/^[a-z0-9_.-]+:[a-z0-9_./-]*\/$/.test(prefix) || prefix.includes('..') || typeof directory !== 'string' || !directory) {
                throw new Error('Invalid MTR UI source root: ' + prefix);
            }
            return { prefix, directory: absolute(directory, workspace) };
        }).sort((a, b) => b.prefix.length - a.prefix.length);
    }

    function moduleResourceId(assets, modules, file) {
        for (const module of modules) {
            const relative = path.relative(module.directory, file);
            if (relative && relative !== '..' && !relative.startsWith('..' + path.sep) && !path.isAbsolute(relative)) {
                return module.prefix + relative.split(path.sep).join('/');
            }
        }
        return resourceId(assets, file);
    }

    function resourceFile(state, resource) {
        if (!/^[a-z0-9_.-]+:[a-z0-9_./-]+$/.test(resource) || resource.includes('..')) {
            throw new Error('Invalid resource ID: ' + resource);
        }
        const module = state.modules.find(item => resource.startsWith(item.prefix));
        return module ? path.join(module.directory, resource.substring(module.prefix.length))
            : path.join(state.assets, resource.replace(':', '/'));
    }

    function loadModuleSources(modules) {
        const sources = {};
        function visit(module, directory) {
            for (const entry of fs.readdirSync(directory, { withFileTypes: true })) {
                const file = path.join(directory, entry.name);
                if (entry.isDirectory()) visit(module, file);
                else if (entry.isFile() && /\.(mtrui|ir\.json)$/.test(entry.name)) {
                    const id = module.prefix + path.relative(module.directory, file).split(path.sep).join('/');
                    if (!(id in sources)) sources[id] = fs.readFileSync(file, 'utf8');
                }
            }
        }
        for (const module of modules) visit(module, module.directory);
        return sources;
    }

    function getContext(document) {
        const config = vscode.workspace.getConfiguration('mtrui', document.uri);
        const workspace = workspacePath(document);
        const assets = absolute(config.get('assetsRoot'), workspace) || detectAssets(document);
        const jar = absolute(config.get('jarPath'), workspace) || path.join(workspace, 'mtr/fabric/build/libs/fabric-4.0.5.jar');
        if (!fs.existsSync(jar)) throw new Error('Set mtrui.jarPath to the built Vastsea MTR jar.');
        const java = config.get('javaPath', 'java');
        const key = java + '\0' + jar;
        if (!backend || backend.closed || backend.key !== key) {
            if (backend) backend.dispose();
            backend = new Backend(java, jar, output);
        }
        const fallback = config.get('fallbackAssets', []).map(file => absolute(file, workspace));
        const builtin = path.join(workspace, 'mtr/fabric/src/main/resources/assets');
        if (fs.existsSync(builtin) && builtin !== assets) fallback.push(builtin);
        const modules = sourceModules(config, workspace);
        const sources = loadModuleSources(modules);
        for (const open of vscode.workspace.textDocuments) {
            if (open.languageId === 'mtrui' && open.uri.scheme === 'file') {
                const id = moduleResourceId(assets, modules, open.uri.fsPath);
                if (id) sources[id] = open.getText();
            }
        }
        const id = moduleResourceId(assets, modules, document.uri.fsPath);
        if (!id) throw new Error('The current .mtrui file is outside the configured assets or source roots.');
        return { config, workspace, assets, fallback, sources, modules, id };
    }

    function publish(document, state, result) {
        const owner = document.uri.toString();
        const previous = diagnosticOwners.get(owner);
        diagnosticOwners.delete(owner);
        if (previous) diagnostics.delete(previous.uri);
        if (!result.ok) {
            const target = result.resource
                ? vscode.Uri.file(resourceFile(state, result.resource))
                : document.uri;
            const open = vscode.workspace.textDocuments.find(candidate => candidate.uri.fsPath === target.fsPath);
            const range = open && result.end > result.start
                ? new vscode.Range(open.positionAt(result.start), open.positionAt(result.end))
                : new vscode.Range(0, 0, 0, 1);
            const diagnostic = new vscode.Diagnostic(range, result.message, vscode.DiagnosticSeverity.Error);
            diagnostic.source = 'MTR UI / CEL';
            diagnosticOwners.set(owner, { uri: target, diagnostic });
        }
        // Imported components may be reported by more than one root; retain other owners' errors.
        const byFile = new Map();
        for (const entry of diagnosticOwners.values()) {
            const key = entry.uri.toString();
            if (!byFile.has(key)) byFile.set(key, { uri: entry.uri, errors: [] });
            const errors = byFile.get(key).errors;
            if (!errors.some(error => error.message === entry.diagnostic.message && error.range.isEqual(entry.diagnostic.range))) errors.push(entry.diagnostic);
        }
        for (const entry of byFile.values()) diagnostics.set(entry.uri, entry.errors);
    }

    async function check(document) {
        if (document.languageId !== 'mtrui' || document.uri.scheme !== 'file') return;
        const version = (documentVersions.get(document.uri.toString()) || 0) + 1;
        documentVersions.set(document.uri.toString(), version);
        try {
            const state = getContext(document);
            const result = await backend.request({ action: 'check', assets: state.assets, entry: state.id, sources: state.sources, fallbackAssets: state.fallback });
            if (documentVersions.get(document.uri.toString()) === version) publish(document, state, result);
        } catch (error) {
            output.appendLine(String(error));
        }
    }

    function snapshot(state, board) {
        const file = absolute(board.snapshotPath, state.workspace) || defaultFixture;
        const open = vscode.workspace.textDocuments.find(document => document.uri.fsPath === file);
        return applyScenario(JSON.parse(open ? open.getText() : fs.readFileSync(file, 'utf8')), board);
    }

    function send(message) {
        if (panel && ready) return panel.webview.postMessage(message);
    }

    function saveBoards() {
        if (boardScope) context.workspaceState.update(boardScope, boards).then(undefined, error => output.appendLine(String(error)));
    }

    function sendState() {
        send({ type: 'state', boards, defaults, scope: boardScope });
        for (const [id, result] of rendered) send({ ...result, id });
    }

    async function refresh() {
        if (rendering || !panel || !activeDocument) return;
        rendering = true;
        let success = true;
        try {
            while (panel && pendingBoards.size) {
                const id = pendingBoards.values().next().value;
                pendingBoards.delete(id);
                const currentBoard = boards.find(item => item.id === id);
                if (!currentBoard) continue;
                const board = { ...currentBoard };
                const currentGeneration = generation, currentRevision = previewRevision;
                const key = renderKey(board);
                let message;
                try {
                    const state = getContext(activeDocument);
                    const result = await backend.request({
                        action: 'preview', assets: state.assets, entry: board.entry, sources: state.sources,
                        fallbackAssets: state.fallback, snapshot: snapshot(state, board), width: board.width, height: board.height,
                        previewSession: board.id, previewRevision: String(currentRevision), previewFrame: rendered.get(id)?.frameId
                    });
                    if (!result.ok) message = { type: 'error', message: result.message };
                    else if (result.unchanged) message = { type: 'unchanged', time: board.time, frameId: result.frameId };
                    else message = { type: 'image', data: 'data:image/png;base64,' + result.png, time: board.time, frameId: result.frameId };
                } catch (error) {
                    message = { type: 'error', message: error.message };
                }
                const current = boards.find(item => item.id === id);
                if (panel && currentGeneration === generation && currentRevision === previewRevision && current && renderKey(current) === key) {
                    if (message.type === 'unchanged') {
                        const previous = rendered.get(id);
                        if (previous?.type === 'image') rendered.set(id, { ...previous, time: board.time });
                    } else rendered.set(id, message);
                    send({ ...message, id });
                    if (message.type === 'error') success = false;
                }
            }
            return success;
        } finally {
            rendering = false;
        }
    }

    function queue(ids, delay = 0) {
        for (const id of ids) pendingBoards.add(id);
        clearTimeout(timer);
        if (delay) timer = setTimeout(refresh, delay);
        else return refresh();
    }

    function schedulePreview(delay = 300) {
        if (panel) {
            previewRevision++;
            return queue(boards.map(board => board.id), delay);
        }
    }

    function html(webview) {
        const nonce = require('crypto').randomBytes(16).toString('base64');
        const media = file => webview.asWebviewUri(vscode.Uri.joinPath(context.extensionUri, 'media', file));
        const body = fs.readFileSync(path.join(context.extensionPath, 'media', 'canvas.html'), 'utf8');
        return '<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">' +
            '<meta http-equiv="Content-Security-Policy" content="default-src \'none\'; img-src data:; style-src ' + webview.cspSource + ' \'unsafe-inline\'; script-src \'nonce-' + nonce + '\'">' +
            '<link rel="stylesheet" href="' + media('canvas.css') + '"></head><body>' + body +
            '<script nonce="' + nonce + '" src="' + media('canvas.js') + '"></script></body></html>';
    }

    async function handleMessage(message) {
        if (message.type === 'ready') {
            ready = true;
            sendState();
        } else if (message.type === 'boards') {
            const previous = new Map(boards.map(board => [board.id, renderKey(board)]));
            boards = normalizeBoards(message.boards, defaults);
            const ids = new Set(boards.map(board => board.id));
            for (const id of rendered.keys()) if (!ids.has(id)) rendered.delete(id);
            for (const id of pendingBoards) if (!ids.has(id)) pendingBoards.delete(id);
            saveBoards();
            queue(boards.filter(board => previous.get(board.id) !== renderKey(board)).map(board => board.id));
        } else if (message.type === 'playback') {
            const changed = [];
            if (!Array.isArray(message.frames)) return;
            for (const frame of message.frames.slice(0, MAX_BOARDS)) {
                if (!frame || !Number.isFinite(frame.time)) continue;
                const board = boards.find(item => item.id === frame.id);
                if (!board) continue;
                board.time = Math.min(120, Math.max(0, frame.time));
                changed.push(board.id);
            }
            queue(changed);
        } else if (message.type === 'chooseEntry' || message.type === 'chooseSnapshot') {
            try {
                const state = getContext(activeDocument);
                const entry = message.type === 'chooseEntry';
                const files = await vscode.window.showOpenDialog({ defaultUri: vscode.Uri.file(entry ? state.modules[0]?.directory || state.assets : state.workspace),
                    canSelectMany: false, filters: entry ? { 'MTR UI': ['mtrui', 'json'] } : { 'Snapshot': ['json'] } });
                if (!files?.length) return;
                const file = files[0].fsPath;
                const value = entry ? moduleResourceId(state.assets, state.modules, file) : file;
                if (!value) return vscode.window.showWarningMessage('Choose a page inside the configured assets or source roots.');
                send({ type: 'field', id: message.id, field: entry ? 'entry' : 'snapshotPath', value });
            } catch (error) { vscode.window.showWarningMessage(error.message); }
        } else if (message.type === 'openSource') {
            try {
                const state = getContext(activeDocument);
                const board = boards.find(item => item.id === message.id);
                if (!board) return;
                const file = resourceFile(state, board.entry);
                if (moduleResourceId(state.assets, state.modules, file) !== board.entry) throw new Error('Page is outside source roots.');
                await vscode.window.showTextDocument(vscode.Uri.file(file), { viewColumn: vscode.ViewColumn.One, preserveFocus: true });
            } catch (error) { vscode.window.showWarningMessage(error.message); }
        } else if (message.type === 'refresh') schedulePreview(0);
    }

    async function openPreview() {
        const document = vscode.window.activeTextEditor?.document;
        if (!document || document.languageId !== 'mtrui') {
            if (panel) return panel.reveal();
            vscode.window.showInformationMessage('Open a .mtrui file first.');
            return;
        }
        let state;
        try { state = getContext(document); }
        catch (error) { vscode.window.showErrorMessage(error.message); return false; }
        activeDocument = document;
        const scope = 'mtrui.artboards.v1:' + state.assets;
        const entry = state.config.get('entry') || state.id;
        defaults = { entry, name: path.basename(entry).replace(/\.mtrui$/, ''), width: state.config.get('previewWidth'),
            height: state.config.get('previewHeight'), snapshotPath: state.config.get('snapshotPath') };
        if (scope !== boardScope) {
            boardScope = scope;
            generation++;
            pendingBoards.clear();
            rendered.clear();
            const stored = context.workspaceState.get(scope);
            if (stored === undefined) {
                const artboardsPath = absolute(state.config.get('artboardsPath'), state.workspace);
                if (artboardsPath) {
                    try {
                        const seed = JSON.parse(fs.readFileSync(artboardsPath, 'utf8'));
                        if (!Array.isArray(seed)) throw new Error('Expected an array of artboards.');
                        boards = normalizeBoards(seed, defaults);
                    } catch (error) {
                        boards = [normalizeBoard({}, defaults)];
                        vscode.window.showWarningMessage('Could not load initial artboards: ' + error.message);
                    }
                } else boards = [normalizeBoard({}, defaults)];
            } else boards = normalizeBoards(stored, defaults);
            saveBoards();
        } else if (boards.length < MAX_BOARDS && !boards.some(board => board.entry === entry)) {
            const y = boards.length ? Math.max(...boards.map(board => board.y + board.height)) + 100 : 0;
            boards.push(normalizeBoard({ x: 0, y }, defaults));
            saveBoards();
        }
        if (panel) panel.reveal(vscode.ViewColumn.Beside);
        else {
            ready = false;
            panel = vscode.window.createWebviewPanel('mtruiPreview', 'MTR UI Preview', vscode.ViewColumn.Beside,
                { enableScripts: true, retainContextWhenHidden: true, localResourceRoots: [vscode.Uri.joinPath(context.extensionUri, 'media')] });
            panel.webview.onDidReceiveMessage(handleMessage);
            panel.onDidDispose(() => { saveBoards(); panel = undefined; ready = false; generation++; clearTimeout(timer); pendingBoards.clear(); });
            panel.webview.html = html(panel.webview);
        }
        sendState();
        return schedulePreview(0);
    }

    context.subscriptions.push(diagnostics, output,
        vscode.commands.registerCommand('mtrui.preview', openPreview),
        vscode.commands.registerCommand('mtrui.refresh', () => schedulePreview(0)),
        vscode.workspace.onDidOpenTextDocument(document => check(document)),
        vscode.workspace.onDidChangeTextDocument(event => {
            if (event.document.languageId === 'mtrui') {
                const key = event.document.uri.toString();
                clearTimeout(checkTimers.get(key));
                checkTimers.set(key, setTimeout(() => { checkTimers.delete(key); check(event.document); }, 350));
            }
            if (panel && (event.document.languageId === 'mtrui' || event.document.languageId === 'json')) schedulePreview();
        }),
        vscode.workspace.onDidSaveTextDocument(document => {
            if (document.languageId === 'mtrui') check(document);
            if (panel) schedulePreview();
        }),
        vscode.workspace.onDidCloseTextDocument(document => { const old = diagnosticOwners.get(document.uri.toString()); if (old) { diagnostics.delete(old.uri); diagnosticOwners.delete(document.uri.toString()); } }),
        vscode.workspace.onDidChangeConfiguration(event => { if (event.affectsConfiguration('mtrui')) { if (backend) backend.dispose(); backend = undefined; if (panel) schedulePreview(0); } }),
        { dispose: () => { saveBoards(); clearTimeout(timer); for (const t of checkTimers.values()) clearTimeout(t); if (backend) backend.dispose(); } });
    for (const document of vscode.workspace.textDocuments) check(document);
}

module.exports = { activate };
