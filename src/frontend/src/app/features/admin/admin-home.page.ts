import { ChangeDetectionStrategy, Component } from '@angular/core';

/** Placeholder landing page for the ADMIN role. */
@Component({
  selector: 'app-admin-home-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="page">
      <h1>Area amministrazione</h1>
      <p>Questa sezione sarà disponibile a breve.</p>
    </section>
  `,
})
export class AdminHomePage {}
