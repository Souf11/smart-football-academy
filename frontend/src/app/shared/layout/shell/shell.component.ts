import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { SidebarComponent } from '../sidebar/sidebar.component';

@Component({
  selector: 'sfa-shell',
  standalone: true,
  imports: [RouterOutlet, SidebarComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="flex h-screen w-full overflow-hidden bg-mist">
      <sfa-sidebar class="hidden lg:flex" />
      <main class="flex-1 overflow-y-auto">
        <div class="mx-auto max-w-[1400px] px-6 py-8 lg:px-10">
          <router-outlet />
        </div>
      </main>
    </div>
  `,
})
export class ShellComponent {}
