import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';

import { AuthService } from '../core/auth';
import { ChatStore } from '../core/chat-store';
import { ThemeService } from '../core/theme';

@Component({
  selector: 'app-login-page',
  host: { class: 'flex h-full items-center justify-center p-4' },
  template: `
    <form
      class="w-full max-w-sm space-y-4 rounded-2xl border border-zinc-200 p-6 shadow-sm dark:border-zinc-800"
      (submit)="submit($event)"
    >
      <div class="text-center">
        <p class="text-sm font-semibold text-zinc-500">Chatvistra</p>
        <h1 class="mt-1 text-2xl font-semibold">
          {{ mode() === 'login' ? 'Welcome back' : 'Create your account' }}
        </h1>
      </div>
      <label class="block text-sm">
        <span class="mb-1 block font-medium">Email</span>
        <input
          #email
          type="email"
          name="email"
          autocomplete="email"
          required
          maxlength="320"
          class="w-full rounded-lg border border-zinc-300 bg-transparent px-3 py-2 dark:border-zinc-700"
        />
      </label>
      <label class="block text-sm">
        <span class="mb-1 block font-medium">Password</span>
        <input
          #password
          type="password"
          name="password"
          required
          [attr.minlength]="mode() === 'register' ? 8 : null"
          maxlength="72"
          [autocomplete]="mode() === 'login' ? 'current-password' : 'new-password'"
          class="w-full rounded-lg border border-zinc-300 bg-transparent px-3 py-2 dark:border-zinc-700"
        />
        @if (mode() === 'register') {
          <span class="mt-1 block text-xs text-zinc-500">At least 8 characters.</span>
        }
      </label>
      @if (error()) {
        <p
          class="rounded-lg border border-red-300 bg-red-50 px-3 py-2 text-sm text-red-700 dark:border-red-800 dark:bg-red-950 dark:text-red-300"
          role="alert"
        >
          {{ error() }}
        </p>
      }
      <button
        type="submit"
        class="w-full rounded-lg bg-zinc-900 px-3 py-2 font-medium text-white disabled:opacity-50 dark:bg-white dark:text-zinc-900"
        [disabled]="busy()"
      >
        {{ mode() === 'login' ? 'Log in' : 'Sign up' }}
      </button>
      <p class="text-center text-sm text-zinc-500">
        {{ mode() === 'login' ? "Don't have an account?" : 'Already have an account?' }}
        <button type="button" class="font-medium text-zinc-900 underline dark:text-white" (click)="toggleMode()">
          {{ mode() === 'login' ? 'Sign up' : 'Log in' }}
        </button>
      </p>
    </form>
  `,
})
export class LoginPage {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly store = inject(ChatStore);
  private readonly returnUrl = inject(ActivatedRoute).snapshot.queryParamMap.get('returnUrl');

  protected readonly mode = signal<'login' | 'register'>('login');
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);

  constructor() {
    inject(ThemeService);
    this.store.reset();
  }

  protected toggleMode(): void {
    this.mode.update((mode) => (mode === 'login' ? 'register' : 'login'));
    this.error.set(null);
  }

  protected async submit(event: Event): Promise<void> {
    event.preventDefault();
    const form = event.target as HTMLFormElement;
    if (!form.reportValidity() || this.busy()) {
      return;
    }
    const data = new FormData(form);
    const email = String(data.get('email')).trim();
    const password = String(data.get('password'));
    this.busy.set(true);
    this.error.set(null);
    try {
      if (this.mode() === 'login') {
        await this.auth.login(email, password);
      } else {
        await this.auth.register(email, password);
      }
      await this.router.navigateByUrl(this.returnUrl?.startsWith('/') ? this.returnUrl : '/');
    } catch (e) {
      this.error.set(this.describe(e));
    } finally {
      this.busy.set(false);
    }
  }

  private describe(error: unknown): string {
    const status = error instanceof HttpErrorResponse ? error.status : 0;
    switch (status) {
      case 401:
        return 'Wrong email or password.';
      case 409:
        return 'An account with this email already exists. Log in instead.';
      case 403:
        return 'Sign-up is limited to invited email addresses.';
      case 400:
        return 'Enter a valid email and a password of 8 to 72 characters.';
      default:
        return 'Could not reach the server. Please try again.';
    }
  }
}
