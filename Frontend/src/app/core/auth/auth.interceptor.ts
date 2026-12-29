import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { from, switchMap } from 'rxjs';
import { AuthService } from './auth.service';

/** Notre API est servie sous /api/ par la même origine (proxy Angular vers le Gateway). */
function isOwnApi(url: string): boolean {
  const { origin, pathname } = new URL(url, document.baseURI);
  return origin === window.location.origin && pathname.startsWith('/api/');
}

/** Ajoute le JWT aux requêtes de notre API, et à elles seules. */
export const authInterceptor: HttpInterceptorFn = (request, next) => {
  if (!isOwnApi(request.url)) return next(request);

  return from(inject(AuthService).getToken()).pipe(
    switchMap(token =>
      next(token ? request.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : request),
    ),
  );
};
