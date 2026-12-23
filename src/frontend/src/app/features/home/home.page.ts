import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { AuthService } from '../../core/auth/auth.service';

@Component({
  selector: 'app-home-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="page">
      <h1>Ciao {{ user()?.firstName }}</h1>
      <p>Qui troverai presto i tuoi chef e le tue prenotazioni.</p>
    </section>
  `,
})
export class HomePage {
  protected readonly user = inject(AuthService).currentUser;
}
