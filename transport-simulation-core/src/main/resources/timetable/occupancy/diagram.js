'use strict';

const occupancyCanvas = $('occupancy-diagram');
const occupancyDiagramLabels = $('occupancy-diagram-labels');
const occupancyPreview = $('occupancy-diagram-viewport');
const occupancyBoardViewport = $('occupancy-viewport');
const occupancyContext = occupancyCanvas.getContext('2d');
let occupancyDiagram;
let occupancyTimeDrag;
let occupancyTimeFrame;

function occupancyRunSegments(runs, stationRows) {
  const segments = [];
  for (const run of runs) {
    const { stopTimes, legStarts } = runTimes(run);
    let previous;
    for (const visit of stationVisits(run.route, stopTimes, legStarts)) {
      const row = stationRows.get(visit.stationId);
      const arrive = visit.arrive ?? visit.depart;
      const depart = visit.depart ?? visit.arrive;
      if (row == null || arrive == null) {
        previous = undefined;
        continue;
      }
      const first = { time: arrive, row, stationId: visit.stationId };
      const last = { ...first, time: depart };
      if (previous) segments.push({ run, first: previous, last: first });
      if (arrive !== depart) segments.push({ run, first, last });
      previous = last;
    }
  }
  return segments;
}

function prepareOccupancyDiagram(stations, range, runColor) {
  const height = Math.max(144, 20 * (stations.length - 1) + 30);
  const step = (height - 28) / Math.max(1, stations.length - 1);
  const ordinate = row => 14 + row * step;
  occupancyCanvas.style.height = height + 'px';
  const width = occupancyCanvas.clientWidth;
  const ratio = Math.min(2, devicePixelRatio || 1);
  occupancyCanvas.width = Math.round(width * ratio);
  occupancyCanvas.height = Math.round(height * ratio);
  occupancyContext.setTransform(ratio, 0, 0, ratio, 0, 0);
  occupancyDiagramLabels.replaceChildren(...stations.map((station, row) => {
    const label = make('span', station.name);
    label.title = station.name;
    label.dataset.stationLabel = station.id;
    label.style.top = ordinate(row) + 'px';
    return label;
  }));
  const rows = new Map(stations.map((station, row) => [station.id, row]));
  const x = time => (time - range.start) / range.span * width;
  const segments = occupancyRunSegments(editor.runs, rows)
    .filter(({ first, last }) => last.time >= range.start && first.time <= range.start + range.span)
    .map(segment => ({ ...segment, ink: runColor(segment.run), start: [x(segment.first.time), ordinate(segment.first.row)],
      end: [x(segment.last.time), ordinate(segment.last.row)] }));
  occupancyDiagram = { ...range, segments, width, height, ordinate, stationCount: stations.length };
  drawOccupancyDiagram();
}

function occupancyHighlightedRuns() {
  return [...occupancy.selectedRuns];
}

function drawOccupancyDiagram() {
  if (!occupancyDiagram) return;
  const { width, height, ordinate, stationCount, start, span, tick, minorTick, segments } = occupancyDiagram;
  const ctx = occupancyContext;
  ctx.clearRect(0, 0, width, height);
  const stroke = (ink, size) => {
    ctx.strokeStyle = ink;
    ctx.lineWidth = size;
    ctx.stroke();
  };
  ctx.beginPath();
  for (let time = Math.ceil(start / minorTick) * minorTick; time <= start + span; time += minorTick) {
    if (time % tick === 0) continue;
    const x = (time - start) / span * width;
    ctx.moveTo(x, 0);
    ctx.lineTo(x, height);
  }
  stroke('#e4ecf4', 1);
  ctx.beginPath();
  for (let time = Math.ceil(start / tick) * tick; time <= start + span; time += tick) {
    const x = (time - start) / span * width;
    ctx.moveTo(x, 0);
    ctx.lineTo(x, height);
  }
  for (let row = 0; row < stationCount; row++) {
    ctx.moveTo(0, ordinate(row));
    ctx.lineTo(width, ordinate(row));
  }
  stroke('#d5e3ec', 1);
  const highlighted = new Set(occupancyHighlightedRuns());
  for (const active of [false, true]) {
    const layer = segments.filter(segment => highlighted.has(segment.run.id) === active);
    ctx.globalAlpha = !active && highlighted.size ? 0.55 : 1;
    for (const [ink, paths] of Map.groupBy(layer, segment => segment.ink)) {
      ctx.beginPath();
      for (const segment of paths) {
        ctx.moveTo(...segment.start);
        ctx.lineTo(...segment.end);
      }
      stroke(ink, active ? 2.5 : 1.15);
    }
  }
  ctx.globalAlpha = 1;
}

function occupancySegmentAt(x, y) {
  let nearest;
  let threshold = 7;
  const highlighted = occupancyHighlightedRuns();
  for (const segment of occupancyDiagram?.segments ?? []) {
    const delta = distance(x, y, segment) - (highlighted.includes(segment.run.id) ? 1.5 : 0);
    if (delta >= threshold) continue;
    nearest = segment;
    threshold = delta;
  }
  return nearest;
}

function occupancyDiagramDestination(sections, routes, segment, preferred) {
  let best;
  for (const [index, section] of sections.entries()) {
    const projected = sectionTrains(section, [segment.run], routes, []);
    for (const [occurrence, train] of projected.entries()) {
      const score = [segment.first, segment.last].reduce((sum, point) => {
        const distances = train.stops.flatMap((stop, row) => {
          const station = section.rows[train.direction ? section.rows.length - 1 - row : row];
          const first = stop.arrive ?? stop.depart;
          const last = stop.depart ?? stop.arrive;
          return station.id === point.stationId && first != null
            ? [Math.max(first - point.time, point.time - last, 0)] : [];
        });
        return sum + Math.min(...distances);
      }, 0);
      if (!Number.isFinite(score)) continue;
      if (!best || score < best.score || (score === best.score && index === preferred)) {
        best = { index, occurrence, score };
      }
    }
  }
  return best;
}

function openOccupancyDiagramSegment(segment, time) {
  const destination = occupancyDiagramDestination(editor.sections, editor.data.routes, segment, editor.index);
  if (!destination) return;
  editor.index = destination.index;
  editor.active = segment.run.id;
  editor.selection.clear();
  $('show-graph').click();
  const train = diagram.trains.filter(candidate => candidate.id === segment.run.id)[destination.occurrence];
  selectTrain(train);
  setRange(dayTime(time) - occupancyDiagram.span / 2, occupancyDiagram.span);
  saveWorkspaceDraft();
  canvas.focus({ preventScroll: true });
}

function queueOccupancyRender() {
  if (occupancyTimeFrame) return;
  occupancyTimeFrame = requestAnimationFrame(() => {
    occupancyTimeFrame = undefined;
    renderPlatformOccupancy();
  });
}

function shiftOccupancyTime(start) {
  Object.assign(occupancy, occupancyRange(start, occupancy.span, occupancy.end));
  queueOccupancyRender();
}

function zoomOccupancy(factor, proportion = 0.5) {
  if (occupancy.start == null || occupancy.drag) return;
  Object.assign(occupancy, occupancyRange(occupancy.start, occupancy.span, occupancy.end, factor, proportion));
  queueOccupancyRender();
}

function bindOccupancyTimePan(element, onClick) {
  element.onpointerdown = event => {
    if (!occupancyDiagram || !event.isPrimary || event.button !== 0
        || (!onClick && !event.target.closest('.occupancy-scale'))) return;
    occupancyTimeDrag = { id: event.pointerId, x: event.clientX, start: occupancy.start, moved: false };
    // Keep capture on the persistent viewport when the lower time ruler is redrawn.
    element.setPointerCapture(event.pointerId);
  };
  element.onpointermove = event => {
    const drag = occupancyTimeDrag;
    if (drag?.id !== event.pointerId) {
      if (onClick) element.dataset.hit = String(Boolean(occupancySegmentAt(event.offsetX, event.offsetY)));
      return;
    }
    const dx = event.clientX - drag.x;
    if (Math.abs(dx) > 4) drag.moved = true;
    if (!drag.moved) return;
    occupancyCanvas.dataset.panning = 'true';
    shiftOccupancyTime(drag.start - dx / occupancyDiagram.width * occupancyDiagram.span);
  };
  element.onpointerup = event => {
    if (occupancyTimeDrag?.id !== event.pointerId) return;
    const { moved } = occupancyTimeDrag;
    occupancyTimeDrag = undefined;
    delete occupancyCanvas.dataset.panning;
    if (!moved) onClick?.(event);
  };
  element.onpointercancel = element.onlostpointercapture = () => {
    occupancyTimeDrag = undefined;
    delete occupancyCanvas.dataset.panning;
  };
}

bindOccupancyTimePan(occupancyCanvas, event => {
  const segment = occupancySegmentAt(event.offsetX, event.offsetY);
  occupancyCanvas.focus({ preventScroll: true });
  selectOccupancyRuns(segment ? [segment.run.id] : [], event.shiftKey);
  occupancy.selected = null;
  renderOccupancyTargets();
  drawOccupancyDiagram();
});

occupancyCanvas.ondblclick = event => {
  const segment = occupancySegmentAt(event.offsetX, event.offsetY);
  if (!segment) return;
  const { start, span, width } = occupancyDiagram;
  const time = Math.max(segment.first.time, Math.min(segment.last.time, start + event.offsetX / width * span));
  openOccupancyDiagramSegment(segment, time);
};

bindOccupancyTimePan(occupancyBoardViewport);

occupancyCanvas.onkeydown = event => {
  if (event.key === 'ArrowLeft' || event.key === 'ArrowRight') {
    event.preventDefault();
    shiftOccupancyTime(occupancy.start + occupancyDiagram.span * (event.key === 'ArrowLeft' ? -0.15 : 0.15));
  } else if (event.key === 'Enter') {
    const highlighted = occupancyHighlightedRuns();
    const segment = occupancyDiagram.segments.find(item => highlighted.includes(item.run.id));
    if (segment) openOccupancyDiagramSegment(segment, Math.max(occupancy.start, segment.first.time));
  }
};

for (const [viewport, other] of [[occupancyPreview, occupancyBoardViewport], [occupancyBoardViewport, occupancyPreview]]) {
  viewport.addEventListener('scroll', () => {
    if (other.scrollLeft !== viewport.scrollLeft) other.scrollLeft = viewport.scrollLeft;
  }, { passive: true });
  viewport.addEventListener('wheel', event => {
    if (!occupancyDiagram || occupancy.drag) return;
    const [dx, dy] = wheelPixels(event, occupancyDiagram.width);
    if (event.ctrlKey || (viewport === occupancyPreview && !event.shiftKey && Math.abs(dy) > Math.abs(dx))) {
      event.preventDefault();
      zoomAtPointer(Math.exp(Math.max(-0.5, Math.min(0.5, dy * 0.003))), event.clientX);
      return;
    }
    const horizontal = event.shiftKey ? dx || dy : Math.abs(dx) > Math.abs(dy) ? dx : 0;
    if (!horizontal) return;
    event.preventDefault();
    shiftOccupancyTime(occupancy.start + horizontal / occupancyDiagram.width * occupancyDiagram.span);
  }, { passive: false });
  bindSafariPinch(viewport, (factor, x) => zoomAtPointer(1 / factor, x + viewport.getBoundingClientRect().left));
  viewport.addEventListener('keydown', event => {
    if (event.ctrlKey || event.metaKey || !['+', '=', '-'].includes(event.key)) return;
    event.preventDefault();
    zoomOccupancy(event.key === '-' ? 1.5 : 2 / 3);
  });
}

function zoomAtPointer(factor, clientX) {
  const plot = occupancyCanvas.getBoundingClientRect();
  if (plot.width > 0) zoomOccupancy(factor, Math.max(0, Math.min(1, (clientX - plot.left) / plot.width)));
}
