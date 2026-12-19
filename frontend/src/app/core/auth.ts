import { HttpClient, HttpErrorResponse, HttpInterceptorFn, HttpParams } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { catchError, firstValueFrom, throwError } from 'rxjs';

export interface User {
  id: string;
  email: string;
}

const AUTH_API = '/api/auth';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private loaded: Promise<void> | null = null;

  readonly user = signal<User | null>(null);

  /** Loads the signed-in user once per page load. */
  ensureLoaded(): Promise<void> {
    this.loaded ??= this.refresh();
    return this.loaded;
  }

  async login(email: string, password: string): Promise<void> {
    const body = new HttpParams().set('email', email).set('password', password);
    await firstValueFrom(this.http.post(`${AUTH_API}/login`, body));
    this.loaded = this.refresh();
    await this.loaded;
  }

  async register(email: string, password: string): Promise<void> {
    await firstValueFrom(this.http.post(`${AUTH_API}/register`, { email, password }));
    await this.login(email, password);
  }

  /** Rejects, leaving the user signed in, if the server did not end the session. */
  async logout(): Promise<void> {
    await firstValueFrom(this.http.post(`${AUTH_API}/logout`, null));
    this.user.set(null);
    await this.router.navigateByUrl('/login');
  }

  /** The server reported that the session is gone. */
  expired(): void {
    this.user.set(null);
    void this.router.navigateByUrl('/login');
  }

  private async refresh(): Promise<void> {
    try {
      this.user.set(await firstValueFrom(this.http.get<User>(`${AUTH_API}/me`)));
    } catch {
      this.user.set(null);
    }
  }
}

export const authGuard: CanActivateFn = async (_route, state) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  await auth.ensureLoaded();
  if (auth.user()) {
    return true;
  }
  const queryParams = state.url === '/' ? {} : { returnUrl: state.url };
  return router.createUrlTree(['/login'], { queryParams });
};

export const guestGuard: CanActivateFn = async () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  await auth.ensureLoaded();
  return auth.user() ? router.parseUrl('/') : true;
};

export const authInterceptor: HttpInterceptorFn = (request, next) => {
  const auth = inject(AuthService);
  return next(request).pipe(
    catchError((error: unknown) => {
      if (
        error instanceof HttpErrorResponse &&
        error.status === 401 &&
        !request.url.startsWith(AUTH_API)
      ) {
        auth.expired();
      }
      return throwError(() => error);
    }),
  );
};
