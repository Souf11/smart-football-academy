import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { SidebarComponent } from '../sidebar/sidebar.component';

@Component({
  selector: 'sfa-shell',
  standalone: true,
  imports: [RouterOutlet, SidebarComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="flex h-dvh w-full flex-col overflow-hidden bg-mist lg:flex-row">
      <sfa-sidebar class="min-w-0 shrink-0 lg:flex" />
      <main class="min-w-0 flex-1 overflow-y-auto">
        <div class="mx-auto max-w-[1400px] px-4 py-6 sm:px-6 lg:px-10 lg:py-8">
          <router-outlet />
        </div>
      </main>
    </div>
  `,
})
export class ShellComponent {}
