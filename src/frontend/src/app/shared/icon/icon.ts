import { ChangeDetectionStrategy, Component, input } from '@angular/core';

export type IconName = 'search' | 'bag' | 'bell' | 'chevron-right' | 'chevron-down' | 'close';

/** Simple stroke icons drawn for the project (24x24 viewBox, currentColor). */
@Component({
  selector: 'app-icon',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { 'aria-hidden': 'true', '[style.width.px]': 'size()', '[style.height.px]': 'size()' },
  styles: `
    :host {
      display: inline-flex;
      flex: none;
    }
    svg {
      width: 100%;
      height: 100%;
    }
  `,
  template: `
    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5"
         stroke-linecap="round" stroke-linejoin="round" focusable="false">
      @switch (name()) {
        @case ('search') {
          <circle cx="10.5" cy="10.5" r="6.5" />
          <path d="M15.5 15.5 21 21" />
        }
        @case ('bag') {
          <path d="M5 8h14l-1 12H6L5 8Z" />
          <path d="M9 8V6a3 3 0 0 1 6 0v2" />
        }
        @case ('bell') {
          <path d="M6 17V11a6 6 0 0 1 12 0v6l1.5 2h-15L6 17Z" />
          <path d="M10 21h4" />
        }
        @case ('chevron-right') {
          <path d="m9 5 7 7-7 7" />
        }
        @case ('chevron-down') {
          <path d="m5 9 7 7 7-7" />
        }
        @case ('close') {
          <path d="M6 6l12 12M18 6 6 18" />
        }
      }
    </svg>
  `,
})
export class IconComponent {
  readonly name = input.required<IconName>();
  readonly size = input(24);
}
