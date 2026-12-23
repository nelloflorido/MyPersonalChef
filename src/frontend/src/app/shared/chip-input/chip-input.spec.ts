import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { ChipInputComponent } from './chip-input';

@Component({
  imports: [ReactiveFormsModule, ChipInputComponent],
  template: `<app-chip-input inputId="c" [formControl]="ctrl" />`,
})
class HostComponent {
  ctrl = new FormControl<string[]>([], { nonNullable: true });
}

@Component({
  imports: [ReactiveFormsModule, ChipInputComponent],
  template: `<app-chip-input inputId="l" [formControl]="ctrl" [maxItems]="2" [maxLength]="3" />`,
})
class LimitedHostComponent {
  ctrl = new FormControl<string[]>([], { nonNullable: true });
}

describe('ChipInputComponent', () => {
  let host: HostComponent;
  let el: HTMLElement;
  let input: HTMLInputElement;
  let fixture: ReturnType<typeof TestBed.createComponent<HostComponent>>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({ imports: [HostComponent] }).compileComponents();
    fixture = TestBed.createComponent(HostComponent);
    host = fixture.componentInstance;
    fixture.detectChanges();
    el = fixture.nativeElement;
    input = el.querySelector('input')!;
  });

  function type(text: string, key?: string) {
    input.value = text;
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    if (key) {
      input.dispatchEvent(new KeyboardEvent('keydown', { key, cancelable: true }));
    }
    fixture.detectChanges();
  }

  const chips = () => Array.from(el.querySelectorAll('.chip')).map((c) => c.textContent!.trim());

  it('adds a chip on Enter', () => {
    type('italiana', 'Enter');
    expect(host.ctrl.value).toEqual(['italiana']);
    expect(chips()).toEqual(['italiana']);
    expect(input.value).toBe('');
  });

  it('adds a chip on comma', () => {
    type('vegana', ',');
    expect(host.ctrl.value).toEqual(['vegana']);
  });

  it('ignores blank and case-insensitive duplicate values', () => {
    type('   ', 'Enter');
    type('Pizza', 'Enter');
    type('pizza', 'Enter');
    expect(host.ctrl.value).toEqual(['Pizza']);
  });

  it('splits pasted "a, b" on commas in the input event', () => {
    type('a, b, c');
    expect(host.ctrl.value).toEqual(['a', 'b']);
    expect(input.value).toBe(' c');
    input.dispatchEvent(new Event('blur'));
    expect(host.ctrl.value).toEqual(['a', 'b', 'c']);
  });

  it('respects maxItems and maxLength', () => {
    const limited = TestBed.createComponent(LimitedHostComponent);
    limited.detectChanges();
    const limitedInput = limited.nativeElement.querySelector('input') as HTMLInputElement;
    limitedInput.value = 'abcdef,x,y,z';
    limitedInput.dispatchEvent(new Event('input'));
    limitedInput.dispatchEvent(new Event('blur'));
    expect(limited.componentInstance.ctrl.value).toEqual(['abc', 'x']);
  });

  it('commits draft on blur and marks touched', () => {
    type('sushi');
    input.dispatchEvent(new Event('blur'));
    expect(host.ctrl.value).toEqual(['sushi']);
    expect(host.ctrl.touched).toBe(true);
  });

  it('removes last chip with Backspace on empty draft', () => {
    host.ctrl.setValue(['a', 'b']);
    fixture.detectChanges();
    type('', 'Backspace');
    expect(host.ctrl.value).toEqual(['a']);
  });

  it('removes a chip via its button', () => {
    host.ctrl.setValue(['a', 'b']);
    fixture.detectChanges();
    (el.querySelectorAll('.chip-remove')[0] as HTMLButtonElement).click();
    expect(host.ctrl.value).toEqual(['b']);
  });

  it('writeValue renders and disabled state disables input', () => {
    host.ctrl.setValue(['x']);
    host.ctrl.disable();
    fixture.detectChanges();
    expect(chips()).toEqual(['x']);
    expect(input.disabled).toBe(true);
  });
});
