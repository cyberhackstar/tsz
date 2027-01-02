import { Component, input } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { User } from './core';

export type Preferences = Pick<
  User,
  'email' | 'emailOptIn' | 'smsOptIn' | 'starterState' | 'foodChoice' | 'experience' | 'starterDays'
>;

@Component({
  selector: 'tsz-intake',
  imports: [FormsModule],
  styles: [
    `
      :host {
        display: block;
        margin: 14px 0;
      }
      .options {
        display: flex;
        gap: 8px 20px;
        flex-wrap: wrap;
        margin: 12px 0;
      }
      .options label {
        display: flex;
        align-items: center;
        gap: 8px;
        color: var(--ink);
      }
      .options input {
        width: 17px;
        min-height: 17px;
        accent-color: var(--gold);
        margin: 0;
      }
      .fields {
        margin: 14px 0;
      }
      small {
        color: var(--mute);
      }
    `,
  ],
  template: `
    <div class="fields">
      <label
        >Contact email<input
          type="email"
          placeholder="Optional"
          [(ngModel)]="email"
          [ngModelOptions]="solo"
          maxlength="254"
      /></label>
      @if (initial()?.starterState !== 'READY') {
        <label
          >Starting plans<select [(ngModel)]="state" [ngModelOptions]="solo">
            <option value="LATER">Choose later</option>
            <option value="AUTO">Create a sample week and meal chart</option>
            <option value="REVIEW">Ask for a personal review</option>
          </select></label
        >
      }
    </div>
    @if (state === 'AUTO' || state === 'REVIEW') {
      <div class="fields">
        <label
          >Food preference<select [(ngModel)]="food" [ngModelOptions]="solo">
            <option value="">Select</option>
            <option value="VEGETARIAN">Vegetarian</option>
            <option value="VEGAN">Vegan</option>
            <option value="MIXED">Mixed</option>
          </select></label
        >
        <label
          >Training experience<select [(ngModel)]="level" [ngModelOptions]="solo">
            <option value="">Select</option>
            <option value="NEW">New</option>
            <option value="REGULAR">Regular</option>
          </select></label
        >
        <label
          >Training days per week<select [(ngModel)]="days" [ngModelOptions]="solo">
            @for (n of [2, 3, 4]; track n) {
              <option [ngValue]="n">{{ n }} days</option>
            }
          </select></label
        >
      </div>
      @if (state === 'AUTO') {
        <small
          >General ideas only. Choose a personal review for under-18s, allergies, injuries or
          medical needs. Existing plans stay in place.</small
        >
        <div class="options">
          <label
            ><input type="checkbox" [ngModelOptions]="solo" [(ngModel)]="confirmed" /> The member is
            18+ and has confirmed general suggestions are appropriate.</label
          >
        </div>
      } @else {
        <small>A coach will need to review this profile. No plans will be generated.</small>
      }
    }
    <small>Only enable channels the member has agreed to use for renewal reminders.</small>
    <div class="options">
      <label
        ><input type="checkbox" [ngModelOptions]="solo" [(ngModel)]="emails" /> Email
        reminders</label
      >
      <label
        ><input type="checkbox" [ngModelOptions]="solo" [(ngModel)]="sms" /> SMS reminders</label
      >
    </div>
    @if (emails && !email.trim()) {
      <small class="bad">Add the member’s email address to continue.</small>
    }
  `,
})
export class IntakeFields {
  initial = input<Preferences | null>(null);
  enquiry = input(false);
  solo = { standalone: true };
  email = '';
  emails = false;
  sms = false;
  state = 'LATER';
  food = '';
  level = '';
  days = 3;
  confirmed = false;
  ngOnInit() {
    const p = this.initial();
    if (!p) return;
    this.email = p.email ?? '';
    this.emails = !this.enquiry() && p.emailOptIn;
    this.sms = !this.enquiry() && p.smsOptIn;
    this.state = p.starterState ?? 'LATER';
    this.food = p.foodChoice ?? '';
    this.level = p.experience ?? '';
    this.days = p.starterDays ?? 3;
    this.confirmed = this.enquiry() && this.state === 'AUTO';
  }
  invalid() {
    return (
      (this.emails && !this.email.trim()) ||
      (this.state === 'AUTO' && (!this.confirmed || !this.food || !this.level))
    );
  }
  value() {
    return {
      email: this.email.trim() || null,
      emailOptIn: this.emails,
      smsOptIn: this.sms,
      starterState: this.state === 'READY' ? null : this.state,
      foodChoice: this.food || null,
      experience: this.level || null,
      starterDays: ['REVIEW', 'AUTO'].includes(this.state) ? this.days : null,
    };
  }
}
