import { HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, computed, inject, input, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../../core/auth/auth.service';
import { LIMITS, PASSWORD_MAX_BYTES, errorMessage, maxBytesValidator } from '../../../shared/forms/form-errors';
import { IconComponent } from '../../../shared/icon/icon';

/** Maps a login HTTP status to the Italian message shown to the user. */
export function loginErrorMessage(status: number): string {
  switch (status) {
    case 401:
      return 'Email o password non corretti.';
    case 403:
      return 'Il tuo account è disabilitato. Contatta l\'assistenza.';
    case 429:
      return 'Troppi tentativi di accesso. Riprova tra qualche minuto.';
    default:
      return 'Si è verificato un errore. Riprova più tardi.';
  }
}

/** Accepts only same-origin relative paths to avoid open redirects. */
export function safeReturnUrl(url: string | undefined | null): string | null {
  if (!url || !url.startsWith('/') || url.startsWith('//') || url.includes('\\')) {
    return null;
  }
  return url;
}

@Component({
  selector: 'app-login-page',
  imports: [ReactiveFormsModule, RouterLink, IconComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './login.page.html',
})
export class LoginPage {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  /** Query params bound through withComponentInputBinding. */
  readonly registered = input<string>();
  readonly returnUrl = input<string>();

  protected readonly showRegisteredBanner = computed(() => this.registered() === '1');
  protected readonly submitting = signal(false);
  protected readonly submitError = signal<string | null>(null);

  protected readonly form = new FormGroup({
    email: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.email, Validators.maxLength(LIMITS.email)],
    }),
    password: new FormControl('', {
      nonNullable: true,
      validators: [
        Validators.required,
        Validators.maxLength(LIMITS.password),
        maxBytesValidator(PASSWORD_MAX_BYTES),
      ],
    }),
  });

  protected emailError(): string | null {
    return errorMessage(this.form.controls.email, 'Email');
  }

  protected passwordError(): string | null {
    return errorMessage(this.form.controls.password, 'Password');
  }

  protected submit(): void {
    if (this.submitting()) {
      return;
    }
    this.form.markAllAsTouched();
    if (this.form.invalid) {
      return;
    }
    this.submitting.set(true);
    this.submitError.set(null);
    this.auth.login(this.form.getRawValue()).subscribe({
      next: (res) => {
        const target = safeReturnUrl(this.returnUrl()) ?? this.auth.homeFor(res.user.role);
        void this.router.navigateByUrl(target);
      },
      error: (err: unknown) => {
        this.submitting.set(false);
        this.submitError.set(
          loginErrorMessage(err instanceof HttpErrorResponse ? err.status : 0),
        );
      },
    });
  }
}
