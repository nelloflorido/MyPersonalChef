import { HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import {
  AbstractControl,
  FormControl,
  FormGroup,
  ReactiveFormsModule,
  Validators,
} from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { map } from 'rxjs';
import { AuthService } from '../../../core/auth/auth.service';
import { RegisterRequest, UserRole } from '../../../core/models/auth.models';
import { ProblemDetail } from '../../../core/models/problem-detail.model';
import { ChipInputComponent } from '../../../shared/chip-input/chip-input';
import {
  LIMITS,
  errorMessage,
  maxBytesValidator,
  mustBeTrueValidator,
  matchValidator,
  notBlankValidator,
  passwordStrengthValidator,
} from '../../../shared/forms/form-errors';
import { IconComponent } from '../../../shared/icon/icon';

const GENERIC_ERROR = 'Si è verificato un errore. Riprova più tardi.';
const INVALID_VALUE = 'Valore non valido.';
const UNMAPPED_ERROR = 'Alcuni dati inseriti non sono validi. Controlla il modulo e riprova.';

/** Creates the typed registration form. Exported to keep it testable. */
export function createRegisterForm() {
  const required = [Validators.required];
  const requiredText = [Validators.required, notBlankValidator];
  const form = new FormGroup(
    {
      role: new FormControl<UserRole>('CLIENTE', { nonNullable: true }),
      firstName: new FormControl('', {
        nonNullable: true,
        validators: [...requiredText, Validators.maxLength(LIMITS.name)],
      }),
      lastName: new FormControl('', {
        nonNullable: true,
        validators: [...requiredText, Validators.maxLength(LIMITS.name)],
      }),
      email: new FormControl('', {
        nonNullable: true,
        validators: [Validators.required, Validators.email, Validators.maxLength(LIMITS.email)],
      }),
      password: new FormControl('', {
        nonNullable: true,
        validators: [
          Validators.required,
          passwordStrengthValidator,
          Validators.maxLength(LIMITS.password),
          maxBytesValidator(LIMITS.password),
        ],
      }),
      confirmPassword: new FormControl('', { nonNullable: true, validators: required }),
      chefProfile: new FormGroup({
        displayName: new FormControl('', {
          nonNullable: true,
          validators: [...requiredText, Validators.maxLength(LIMITS.displayName)],
        }),
        city: new FormControl('', {
          nonNullable: true,
          validators: [...requiredText, Validators.maxLength(LIMITS.city)],
        }),
        bio: new FormControl('', {
          nonNullable: true,
          validators: [...requiredText, Validators.maxLength(LIMITS.bio)],
        }),
        cuisines: new FormControl<string[]>([], {
          nonNullable: true,
          validators: [...required, Validators.maxLength(LIMITS.cuisinesMaxItems)],
        }),
      }),
      privacyAccepted: new FormControl(false, {
        nonNullable: true,
        validators: [mustBeTrueValidator],
      }),
    },
    { validators: matchValidator('password', 'confirmPassword') },
  );
  form.controls.chefProfile.disable();
  return form;
}

/** Maps a backend field name (e.g. "chefProfile.city") to a control of the form. */
export function findControl(
  form: ReturnType<typeof createRegisterForm>,
  field: string,
): AbstractControl | null {
  // Strip array indexes: "chefProfile.cuisines[0]" -> "chefProfile.cuisines".
  const path = field.replace(/\[\d+\]/g, '');
  return form.get(path.split('.'));
}

@Component({
  selector: 'app-register-page',
  imports: [ReactiveFormsModule, RouterLink, ChipInputComponent, IconComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './register.page.html',
  styleUrl: './register.page.scss',
})
export class RegisterPage {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  protected readonly form = createRegisterForm();
  protected readonly limits = LIMITS;
  protected readonly submitting = signal(false);
  protected readonly submitError = signal<string | null>(null);

  protected readonly isChef = toSignal(
    this.form.controls.role.valueChanges.pipe(map((role) => role === 'CHEF')),
    { initialValue: false },
  );

  protected setRole(role: UserRole): void {
    this.form.controls.role.setValue(role);
    if (role === 'CHEF') {
      this.form.controls.chefProfile.enable();
    } else {
      this.form.controls.chefProfile.disable();
    }
  }

  protected error(path: string, label: string): string | null {
    return errorMessage(this.form.get(path.split('.')), label);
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

    this.auth.register(this.buildRequest()).subscribe({
      next: () =>
        void this.router.navigate(['/login'], { queryParams: { registered: '1' } }),
      error: (err: unknown) => {
        this.submitting.set(false);
        this.handleError(err);
      },
    });
  }

  private buildRequest(): RegisterRequest {
    const v = this.form.getRawValue();
    const request: RegisterRequest = {
      email: v.email.trim(),
      password: v.password,
      firstName: v.firstName.trim(),
      lastName: v.lastName.trim(),
      role: v.role,
      privacyAccepted: true,
    };
    if (v.role === 'CHEF') {
      request.chefProfile = {
        displayName: v.chefProfile.displayName.trim(),
        city: v.chefProfile.city.trim(),
        bio: v.chefProfile.bio.trim(),
        cuisines: v.chefProfile.cuisines,
      };
    }
    return request;
  }

  private handleError(err: unknown): void {
    if (!(err instanceof HttpErrorResponse)) {
      this.submitError.set(GENERIC_ERROR);
      return;
    }
    if (err.status === 409) {
      this.setServerError(this.form.controls.email, 'Esiste già un account con questa email.');
      return;
    }
    if (err.status === 400) {
      const problem = err.error as ProblemDetail | null;
      let unmapped = false;
      for (const fieldError of problem?.errors ?? []) {
        const control = findControl(this.form, fieldError.field);
        if (control instanceof FormControl) {
          // Server messages are in English: show a generic Italian one on known fields.
          this.setServerError(control, INVALID_VALUE);
        } else {
          // Unknown field or a FormGroup (e.g. chefProfile): no inline slot, use the alert.
          unmapped = true;
        }
      }
      if (unmapped) {
        this.submitError.set(UNMAPPED_ERROR);
      } else if (!problem?.errors?.length) {
        this.submitError.set(problem?.detail || GENERIC_ERROR);
      }
      return;
    }
    this.submitError.set(GENERIC_ERROR);
  }

  private setServerError(control: AbstractControl, message: string): void {
    control.setErrors({ ...control.errors, server: message });
    control.markAsTouched();
  }
}
