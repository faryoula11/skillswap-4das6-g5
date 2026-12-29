import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { ForumModeration } from './forum-moderation';

describe('ForumModeration', () => {
  it('liste les signalements en attente et supprime le contenu signalé', () => {
    TestBed.configureTestingModule({
      imports: [ForumModeration],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(ForumModeration);
    let removed = 0;
    fixture.componentInstance.contentRemoved.subscribe(() => removed++);

    http.expectOne(r => r.url === '/api/forum/admin/reports' && r.params.get('status') === 'PENDING').flush({
      content: [{ id: 7, targetType: 'ANSWER', targetId: 3, reporterId: 'u1', reason: 'Spam', status: 'PENDING',
        createdAt: new Date().toISOString(), resolvedAt: null, topicId: 12 }],
      page: 0, size: 50, totalElements: 1, totalPages: 1,
    });
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Spam');
    expect(el.querySelector('a')?.getAttribute('href')).toBe('/forum/12');

    const remove = [...el.querySelectorAll('button')].find(b => b.textContent?.includes('Supprimer le contenu'))!;
    remove.click();
    const req = http.expectOne('/api/forum/admin/reports/7');
    expect(req.request.method).toBe('PATCH');
    expect(req.request.body).toEqual({ accepted: true, removeContent: true });
    req.flush({});
    fixture.detectChanges();
    expect(removed).toBe(1);
    expect(el.textContent).toContain('Aucun signalement en attente.');
  });
});
