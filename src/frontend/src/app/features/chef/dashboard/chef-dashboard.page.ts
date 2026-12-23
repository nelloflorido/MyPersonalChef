import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { AuthService } from '../../../core/auth/auth.service';

@Component({
  selector: 'app-chef-dashboard-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="page">
      <h1>Dashboard chef</h1>
      <p>Benvenuto {{ user()?.chefProfile?.displayName ?? user()?.firstName }}. Qui gestirai disponibilità e prenotazioni.</p>
    </section>
  `,
})
export class ChefDashboardPage {
  protected readonly user = inject(AuthService).currentUser;
}
