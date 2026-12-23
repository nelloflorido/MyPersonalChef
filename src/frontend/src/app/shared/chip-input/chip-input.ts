import { ChangeDetectionStrategy, Component, forwardRef, input, signal } from '@angular/core';
import { ControlValueAccessor, NG_VALUE_ACCESSOR } from '@angular/forms';
import { IconComponent } from '../icon/icon';

/** Multi-value text input rendered as chips. Value: string[]. Enter or comma adds a chip. */
@Component({
  selector: 'app-chip-input',
  imports: [IconComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  providers: [
    { provide: NG_VALUE_ACCESSOR, useExisting: forwardRef(() => ChipInputComponent), multi: true },
  ],
  templateUrl: './chip-input.html',
  styleUrl: './chip-input.scss',
})
export class ChipInputComponent implements ControlValueAccessor {
  readonly inputId = input.required<string>();
  readonly describedBy = input<string | null>(null);
  readonly invalid = input(false);
  readonly placeholder = input('');
  /** Maximum number of chips; further entries are ignored. */
  readonly maxItems = input(Number.POSITIVE_INFINITY);
  /** Maximum characters per chip. */
  readonly maxLength = input(Number.POSITIVE_INFINITY);

  protected readonly chips = signal<string[]>([]);
  protected readonly draft = signal('');
  protected readonly disabled = signal(false);

  private onChange: (value: string[]) => void = () => undefined;
  private onTouched: () => void = () => undefined;

  writeValue(value: string[] | null): void {
    this.chips.set(value ?? []);
  }

  registerOnChange(fn: (value: string[]) => void): void {
    this.onChange = fn;
  }

  registerOnTouched(fn: () => void): void {
    this.onTouched = fn;
  }

  setDisabledState(isDisabled: boolean): void {
    this.disabled.set(isDisabled);
  }

  protected onInput(event: Event): void {
    const target = event.target as HTMLInputElement;
    const value = target.value;
    if (value.includes(',')) {
      // Pasted text such as "a, b": every part before the last comma becomes a chip.
      const parts = value.split(',');
      const rest = parts.pop() ?? '';
      for (const part of parts) {
        this.addChip(part);
      }
      target.value = rest;
      this.draft.set(rest);
      return;
    }
    // Not a native maxlength attribute: it would truncate pasted "a, b, c" lists.
    const limited = value.slice(0, this.maxLength());
    if (limited !== value) {
      target.value = limited;
    }
    this.draft.set(limited);
  }

  protected onKeydown(event: KeyboardEvent): void {
    if (event.key === 'Enter' || event.key === ',') {
      event.preventDefault();
      this.commitDraft();
    } else if (event.key === 'Backspace' && !this.draft() && this.chips().length) {
      this.remove(this.chips().length - 1);
    }
  }

  protected onBlur(): void {
    this.commitDraft();
    this.onTouched();
  }

  protected remove(index: number): void {
    this.chips.update((list) => list.filter((_, i) => i !== index));
    this.onChange(this.chips());
  }

  private commitDraft(): void {
    this.addChip(this.draft());
    this.draft.set('');
  }

  private addChip(raw: string): void {
    const value = raw.trim().slice(0, this.maxLength());
    if (!value || this.chips().length >= this.maxItems()) {
      return;
    }
    const exists = this.chips().some((c) => c.toLowerCase() === value.toLowerCase());
    if (!exists) {
      this.chips.update((list) => [...list, value]);
      this.onChange(this.chips());
    }
  }
}
