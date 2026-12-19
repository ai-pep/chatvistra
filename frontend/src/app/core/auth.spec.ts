import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { AuthService } from './auth';

describe('AuthService', () => {
  let auth: AuthService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([{ path: '**', children: [] }])],
    });
    auth = TestBed.inject(AuthService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('treats a 401 from /me as signed out', async () => {
    const loaded = auth.ensureLoaded();
    http.expectOne('/api/auth/me').flush(null, { status: 401, statusText: 'Unauthorized' });
    await loaded;

    expect(auth.user()).toBeNull();
  });

  it('logs in with a form post and then loads the user', async () => {
    const done = auth.login('bob@example.com', 'p&ss word');

    const login = http.expectOne('/api/auth/login');
    expect(login.request.method).toBe('POST');
    expect(login.request.body.toString()).toBe('email=bob@example.com&password=p%26ss%20word');
    login.flush(null, { status: 204, statusText: 'No Content' });
    await Promise.resolve();
    http.expectOne('/api/auth/me').flush({ id: 'u1', email: 'bob@example.com' });
    await done;

    expect(auth.user()).toEqual({ id: 'u1', email: 'bob@example.com' });
  });

  it('stays signed in when logout fails', async () => {
    auth.user.set({ id: 'u1', email: 'bob@example.com' });
    const done = auth.logout();
    http.expectOne('/api/auth/logout').error(new ProgressEvent('error'));

    await expect(done).rejects.toBeTruthy();
    expect(auth.user()).toEqual({ id: 'u1', email: 'bob@example.com' });
  });

  it('clears the user on logout', async () => {
    auth.user.set({ id: 'u1', email: 'bob@example.com' });
    const done = auth.logout();
    http.expectOne('/api/auth/logout').flush(null, { status: 204, statusText: 'No Content' });
    await done;

    expect(auth.user()).toBeNull();
  });
});
