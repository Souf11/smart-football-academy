import { ChangeDetectionStrategy, Component, ElementRef, computed, effect, input, output, signal, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ImagePoint, PitchArea, PitchCalibration } from '../../core/models/video-analysis.model';
import { areaBounds, isConvex, pitchLines, squareToQuad } from './video-geometry';

const START: ImagePoint[] = [{ x: 0.2, y: 0.25 }, { x: 0.8, y: 0.25 }, { x: 0.9, y: 0.8 }, { x: 0.1, y: 0.8 }];
const CORNERS = ['en haut à gauche', 'en haut à droite', 'en bas à droite', 'en bas à gauche'];

@Component({
  selector: 'sfa-pitch-calibrator',
  standalone: true,
  imports: [FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <p class="mb-3 max-w-prose text-sm text-night-900/75">
      Placez les quatre points sur les coins de la zone choisie. Les lignes jaunes doivent recouvrir celles du terrain :
      c’est ce qui permet de mesurer les distances et les vitesses.
    </p>
    <div class="mb-3 flex flex-wrap items-end gap-3">
      <label class="text-sm font-semibold">Zone visible
        <select class="input-field mt-1 !py-2" name="area" [ngModel]="area()" (ngModelChange)="area.set($event)">
          <option value="FULL">Terrain entier</option>
          <option value="LEFT_HALF">Moitié gauche</option>
          <option value="RIGHT_HALF">Moitié droite</option>
          <option value="LEFT_BOX">Surface de réparation gauche</option>
          <option value="RIGHT_BOX">Surface de réparation droite</option>
        </select>
      </label>
      <label class="text-sm font-semibold">Longueur du terrain (m)
        <input class="input-field mt-1 !py-2" type="number" name="length" min="40" max="130" [ngModel]="length()" (ngModelChange)="length.set($event)" />
      </label>
      <label class="text-sm font-semibold">Largeur (m)
        <input class="input-field mt-1 !py-2" type="number" name="width" min="25" max="100" [ngModel]="breadth()" (ngModelChange)="breadth.set($event)" />
      </label>
    </div>

    <div class="overflow-hidden rounded-xl bg-night-900 p-6">
      <div #stage class="relative mx-auto w-fit touch-none select-none">
        <video #video class="block max-h-[62vh] max-w-full" [src]="src()" muted playsinline preload="auto"
          (loadedmetadata)="ready(video)" (error)="failed.set(true)"></video>
        @if (loaded()) {
          <svg class="pointer-events-none absolute inset-0 h-full w-full overflow-visible" viewBox="0 0 1 1" preserveAspectRatio="none" aria-hidden="true">
            <polygon [attr.points]="outline()" fill="#facc15" fill-opacity="0.08" stroke="#facc15" stroke-width="2" vector-effect="non-scaling-stroke" />
            @for (line of markings(); track $index) {
              <polyline [attr.points]="line" fill="none" stroke="#facc15" stroke-width="1.5" stroke-opacity="0.85" vector-effect="non-scaling-stroke" />
            }
          </svg>
          @for (point of points(); track $index) {
            <button type="button"
              class="absolute h-11 w-11 -translate-x-1/2 -translate-y-1/2 cursor-grab rounded-full focus-visible:outline focus-visible:outline-2 focus-visible:outline-white active:cursor-grabbing"
              [style.left.%]="point.x * 100" [style.top.%]="point.y * 100"
              [attr.aria-label]="'Coin ' + corners[$index] + '. Utilisez les flèches pour le déplacer.'"
              (pointerdown)="grab($event)" (pointermove)="drag($event, $index)" (keydown)="nudge($event, $index)">
              <span class="mx-auto block h-4 w-4 rounded-full border-2 border-night-900 ring-2 ring-white" [class.bg-amber]="placed().has($index)" [class.bg-white]="!placed().has($index)"></span>
            </button>
          }
        }
      </div>
    </div>
    @if (failed()) {
      <p class="mt-2 text-sm text-rose-700" role="alert">Votre navigateur ne peut pas afficher cette vidéo. Vous pouvez continuer sans mesurer les distances.</p>
    }
    @if (loaded() && duration() > 1) {
      <label class="mt-3 flex items-center gap-3 text-sm">Image utilisée
        <input class="min-w-0 flex-1 accent-pitch" type="range" min="0" step="0.1" [max]="duration() - 0.2" [ngModel]="time()" (ngModelChange)="seek(+$event)" />
        <span class="tabular-nums">{{ time().toFixed(1) }} s</span>
      </label>
    }
    @if (loaded() && valid() && placed().size < 4) {
      <p class="mt-2 text-sm" role="status">Points placés : {{ placed().size }} sur 4.</p>
    }
    @if (loaded() && !valid()) {
      <p class="mt-2 text-sm text-rose-700" role="alert">{{ dimensionsValid() ? 'Les coins se croisent : gardez-les dans l’ordre autour de la zone.' : 'Longueur : 40 à 130 m. Largeur : 25 à 100 m.' }}</p>
    }
  `,
})
export class PitchCalibratorComponent {
  readonly src = input.required<string>();
  readonly initial = input<PitchCalibration | null>(null);
  /** Emits null while the marked shape cannot be used. */
  readonly calibrationChange = output<PitchCalibration | null>();

  readonly corners = CORNERS;
  readonly points = signal<ImagePoint[]>(START);
  readonly area = signal<PitchArea>('FULL');
  readonly length = signal(105);
  readonly breadth = signal(68);
  readonly time = signal(0);
  readonly duration = signal(0);
  readonly loaded = signal(false);
  readonly failed = signal(false);
  /** Corners start at arbitrary places, so they only count once the coach has moved them. */
  readonly placed = signal<ReadonlySet<number>>(new Set());
  private readonly stage = viewChild.required<ElementRef<HTMLElement>>('stage');
  private readonly video = viewChild.required<ElementRef<HTMLVideoElement>>('video');

  readonly dimensionsValid = computed(() => this.length() >= 40 && this.length() <= 130 && this.breadth() >= 25 && this.breadth() <= 100);
  readonly valid = computed(() => this.dimensionsValid() && isConvex(this.points()));
  readonly outline = computed(() => this.points().map(({ x, y }) => `${x},${y}`).join(' '));
  readonly markings = computed(() => {
    if (!this.valid()) return [];
    const [x0, y0, x1, y1] = areaBounds(this.area(), this.length(), this.breadth());
    const map = squareToQuad(this.points());
    return pitchLines(this.area(), this.length(), this.breadth()).map((line) => line.map(([x, y]) => {
      const point = map((x - x0) / (x1 - x0), (y - y0) / (y1 - y0));
      return `${point.x},${point.y}`;
    }).join(' '));
  });

  constructor() {
    effect(() => {
      const saved = this.initial();
      if (!saved) return;
      this.points.set(saved.points);
      this.area.set(saved.area);
      this.length.set(saved.lengthM);
      this.breadth.set(saved.widthM);
      this.time.set(saved.atSeconds);
      this.placed.set(new Set([0, 1, 2, 3]));
    }, { allowSignalWrites: true });
    effect(() => {
      this.calibrationChange.emit(this.loaded() && this.valid() && this.placed().size === 4 ? {
        atSeconds: this.time(), area: this.area(), lengthM: this.length(), widthM: this.breadth(), points: this.points(),
      } : null);
    }, { allowSignalWrites: true });
  }

  ready(video: HTMLVideoElement): void {
    this.duration.set(Number.isFinite(video.duration) ? video.duration : 0);
    this.loaded.set(true);
    video.currentTime = this.time();
  }

  seek(seconds: number): void {
    this.time.set(seconds);
    this.video().nativeElement.currentTime = seconds;
  }

  grab(event: PointerEvent): void {
    (event.currentTarget as HTMLElement).setPointerCapture(event.pointerId);
  }

  drag(event: PointerEvent, index: number): void {
    if (!(event.currentTarget as HTMLElement).hasPointerCapture(event.pointerId)) return;
    const box = this.stage().nativeElement.getBoundingClientRect();
    this.move(index, (event.clientX - box.left) / box.width, (event.clientY - box.top) / box.height);
  }

  nudge(event: KeyboardEvent, index: number): void {
    const step = event.shiftKey ? 0.02 : 0.002;
    const [dx, dy] = { ArrowLeft: [-step, 0], ArrowRight: [step, 0], ArrowUp: [0, -step], ArrowDown: [0, step] }[event.key] ?? [0, 0];
    if (!dx && !dy) return;
    event.preventDefault();
    this.move(index, this.points()[index].x + dx, this.points()[index].y + dy);
  }

  private move(index: number, x: number, y: number): void {
    this.placed.update((placed) => new Set(placed).add(index));
    const clamp = (value: number) => Math.round(Math.max(-0.02, Math.min(1.02, value)) * 10000) / 10000;
    this.points.update((points) => points.map((point, i) => i === index ? { x: clamp(x), y: clamp(y) } : point));
  }
}
