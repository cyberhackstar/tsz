import { Component } from '@angular/core';
import {
  LucideSnowflake,
  LucideShowerHead,
  LucideShieldCheck,
  LucideDumbbell,
  LucideDynamicIcon,
} from '@lucide/angular';
@Component({
  selector: 'tsz-amenities',
  imports: [LucideDynamicIcon],
  template: `@for (feature of features; track feature[1]) {
    <div><svg [lucideIcon]="feature[0]" size="24" strokeWidth="1.7" />{{ feature[1] }}</div>
  }`,
})
export class Amenities {
  features = [
    [LucideDumbbell, 'Expert trainers'],
    [LucideSnowflake, 'Air-conditioned'],
    [LucideShowerHead, 'Steam & showers'],
    [LucideShieldCheck, 'Clean facilities'],
  ] as const;
}
