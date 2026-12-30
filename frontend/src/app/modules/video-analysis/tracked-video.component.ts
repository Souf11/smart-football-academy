import { ChangeDetectionStrategy, Component, ElementRef, OnDestroy, computed, input, output, signal, viewChild } from '@angular/core';
import { PlayerTrack, VideoReport } from '../../core/models/video-analysis.model';
import { boxAt } from './video-geometry';

/** Plays a match with a selectable frame around every followed player. */
@Component({
  selector: 'sfa-tracked-video',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="flex justify-center overflow-hidden rounded-t-2xl bg-night-900">
      <div class="relative w-fit">
        <video #video class="block max-h-[58vh] max-w-full" [src]="src()" playsinline preload="auto" muted
          (click)="toggle()" (play)="start()" (pause)="stop()" (ended)="stop()" (seeked)="read()"
          (loadedmetadata)="duration.set(video.duration)" (loadeddata)="read()" (error)="failed.set(true)"></video>
        @if (showBoxes()) {
          <div class="pointer-events-none absolute inset-0 overflow-hidden">
            @for (item of boxes(); track item.id) {
              <button type="button" tabindex="-1" class="pointer-events-auto absolute rounded-sm border-2"
                [class.border-dashed]="!item.selected && dimmed()" [class.opacity-50]="!item.selected && dimmed()"
                [style.left.%]="item.x" [style.top.%]="item.y" [style.width.%]="item.width" [style.height.%]="item.height"
                style="min-width: 16px; min-height: 16px; transform: translate(-50%, -50%)"
                [style.border-color]="item.selected ? '#facc15' : item.colour" [attr.aria-label]="'Sélectionner ' + item.name"
                (click)="playerSelect.emit(item.id)">
                @if (item.selected) {
                  <span class="absolute bottom-full left-1/2 mb-1 -translate-x-1/2 whitespace-nowrap rounded bg-amber px-1.5 py-0.5 text-xs font-bold text-night-900">{{ item.name }}</span>
                }
              </button>
            }
          </div>
        }
      </div>
    </div>
    @if (failed()) { <p class="p-4 text-sm text-rose-700" role="alert">La vidéo ne peut pas être lue. Rechargez la page pour obtenir un nouvel accès.</p> }
    <div class="flex flex-wrap items-center gap-x-4 gap-y-2 px-4 py-3">
      <button type="button" class="btn-primary !px-4 !py-2" (click)="toggle()">{{ playing() ? 'Pause' : 'Lire' }}</button>
      <input class="min-w-32 flex-1 accent-pitch" type="range" min="0" step="0.05" [max]="duration()" [value]="time()" aria-label="Position dans la vidéo"
        (input)="seek(+$any($event.target).value)" />
      <span class="text-sm tabular-nums text-night-900/70">{{ clock(time()) }} / {{ clock(duration()) }}</span>
      @if (tracks().length) {
        <label class="flex items-center gap-2 text-sm"><input type="checkbox" class="h-4 w-4 accent-pitch" [checked]="showBoxes()" (change)="showBoxes.set(!showBoxes())" />Afficher les joueurs</label>
      }
    </div>
  `,
})
export class TrackedVideoComponent implements OnDestroy {
  readonly src = input.required<string>();
  readonly tracks = input<PlayerTrack[]>([]);
  readonly reports = input<VideoReport[]>([]);
  readonly selectedId = input('');
  readonly playerSelect = output<string>();

  readonly time = signal(0);
  readonly duration = signal(0);
  readonly playing = signal(false);
  readonly failed = signal(false);
  readonly showBoxes = signal(true);
  readonly dimmed = computed(() => !!this.selectedId());
  private readonly video = viewChild.required<ElementRef<HTMLVideoElement>>('video');
  private readonly byId = computed(() => new Map(this.reports().map((report) => [report.id, report])));
  private frame = 0;

  readonly boxes = computed(() => this.tracks().flatMap((track) => {
    const report = this.byId().get(track.reportId);
    const box = report && boxAt(track.points, this.time());
    if (!box) return [];
    const { teamGroup, shirtColour, playerName } = report.stats;
    return [{
      id: report.id, name: playerName, selected: report.id === this.selectedId(),
      colour: teamGroup && shirtColour ? shirtColour : '#d4d4d4',
      x: (box.x + box.width / 2) / 10, y: (box.y + box.height / 2) / 10, width: box.width / 10, height: box.height / 10,
    }];
  }));

  ngOnDestroy(): void { cancelAnimationFrame(this.frame); }

  toggle(): void {
    const video = this.video().nativeElement;
    if (video.paused) void video.play().catch(() => undefined); else video.pause();
  }

  seek(seconds: number): void {
    this.time.set(seconds);
    this.video().nativeElement.currentTime = seconds;
  }

  start(): void {
    this.playing.set(true);
    const tick = () => { this.read(); this.frame = requestAnimationFrame(tick); };
    cancelAnimationFrame(this.frame);
    tick();
  }

  stop(): void {
    this.playing.set(false);
    cancelAnimationFrame(this.frame);
    this.read();
  }

  read(): void { this.time.set(this.video().nativeElement.currentTime); }

  clock(seconds: number): string {
    const whole = Math.floor(seconds || 0);
    return `${Math.floor(whole / 60)}:${String(whole % 60).padStart(2, '0')}`;
  }
}
