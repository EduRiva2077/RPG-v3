import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { routes } from './app.routes';

describe('Lobby', () => {
  beforeEach(() => TestBed.configureTestingModule({
    providers: [provideRouter(routes), provideHttpClient(), provideHttpClientTesting()],
  }));

  it('lista as campanhas vindas da API', async () => {
    const harness = await RouterTestingHarness.create('/');
    TestBed.inject(HttpTestingController).expectOne('/api/v1/campaigns')
      .flush([{ id: '1', name: 'Lua de Sangue', createdAt: '2026-12-01T00:00:00Z', updatedAt: '2026-12-01T00:00:00Z' }]);
    harness.detectChanges();
    expect(harness.routeNativeElement?.textContent).toContain('Lua de Sangue');
  });

  it('renomeia e exclui, avisando o que será perdido', async () => {
    const harness = await RouterTestingHarness.create('/');
    const http = TestBed.inject(HttpTestingController);
    const moon = { id: '1', name: 'Lua de Sangue', createdAt: '2026-12-01T00:00:00Z', updatedAt: '2026-12-01T00:00:00Z', divineRules: false };
    http.expectOne('/api/v1/campaigns').flush([moon]);
    harness.detectChanges();
    const page = harness.routeNativeElement!;
    const click = (text: string) => {
      Array.from(page.querySelectorAll('button')).find((b) => b.textContent?.trim() === text)!.click();
      harness.detectChanges();
    };

    click('Editar');
    await harness.fixture.whenStable();
    const field = page.querySelector<HTMLInputElement>('.rename input')!;
    expect(field.value).toBe('Lua de Sangue');
    field.value = 'Lua Nova';
    field.dispatchEvent(new Event('input'));
    page.querySelector<HTMLInputElement>('.rename input[type=checkbox]')!.click();
    harness.detectChanges();
    click('Salvar');
    const put = http.expectOne({ method: 'PUT', url: '/api/v1/campaigns/1' });
    expect(put.request.body).toEqual({ name: 'Lua Nova', divineRules: true });
    put.flush({ ...moon, name: 'Lua Nova' });
    harness.detectChanges();
    expect(page.querySelector('.entries')!.textContent).toContain('Lua Nova');

    const ask = spyOn(window, 'confirm').and.returnValues(false, true);
    for (const answer of [false, true]) {
      click('Excluir');
      http.expectOne('/api/v1/campaigns/1/scenes').flush([{}, {}]);
      http.expectOne('/api/v1/campaigns/1/characters').flush([{}]);
      expect(ask.calls.mostRecent().args[0]).toContain('2 cenas e 1 ficha');
      const sent = http.match({ method: 'DELETE', url: '/api/v1/campaigns/1' });
      expect(sent.length).toBe(answer ? 1 : 0);
      sent.forEach((s) => s.flush(null));
      harness.detectChanges();
    }
    expect(page.textContent).toContain('Nenhuma campanha ainda');
  });

  it('avisa quando o backend está fora do ar', async () => {
    const harness = await RouterTestingHarness.create('/');
    TestBed.inject(HttpTestingController).expectOne('/api/v1/campaigns')
      .error(new ProgressEvent('error'), { status: 0 });
    harness.detectChanges();
    expect(harness.routeNativeElement?.querySelector('[role=alert]')?.textContent).toContain('Sem conexão');
  });

  it('espera o sistema iniciar e abre sozinha', async () => {
    jasmine.clock().install();
    try {
      const http = () => TestBed.inject(HttpTestingController);
      const harness = await RouterTestingHarness.create('/');
      const page = () => harness.routeNativeElement!;
      http().expectOne('/api/v1/campaigns').flush('', { status: 502, statusText: 'Bad Gateway' });
      harness.detectChanges();
      expect(page().querySelector('[role=status]')?.textContent).toContain('iniciando');
      jasmine.clock().tick(3000);
      http().expectOne('/api/v1/campaigns').flush([]);
      harness.detectChanges();
      expect(page().querySelector('[role=status], [role=alert]')).toBeNull();
      expect(page().textContent).toContain('Nenhuma campanha ainda');
    } finally {
      jasmine.clock().uninstall();
    }
  });
});
