import { Component, inject } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { Toast } from './core';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet],
  template: `<router-outlet />
    @if (toast.text()) {
      <div class="toast" role="status">{{ toast.text() }}</div>
    }`,
})
export class App {
  toast = inject(Toast);
}
