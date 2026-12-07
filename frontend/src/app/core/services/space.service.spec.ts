import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { API_BASE_URL } from '../config/api-base-url';
import { Space } from '../models';
import { SpaceService, inSpace } from './space.service';

const PERSONAL: Space = { id: 5, name: 'Personal', personal: true, baseCurrency: 'BRL', role: 'OWNER' };
const SHARED: Space = { id: 9, name: 'Casa (test)', personal: false, baseCurrency: 'USD', role: 'OWNER' };

describe('SpaceService', () => {
  let http: HttpTestingController;

  function setUp(stored: string | null): SpaceService {
    try {
      if (stored === null) localStorage.removeItem('pf.space');
      else localStorage.setItem('pf.space', stored);
    } catch {
      /* no storage */
    }
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), { provide: API_BASE_URL, useValue: 'http://api.test/api/v1' }],
    });
    http = TestBed.inject(HttpTestingController);
    return TestBed.inject(SpaceService);
  }

  afterEach(() => http.verify());

  it('has no active space (and refuses data URLs) until the list is loaded', () => {
    const service = setUp(null);
    expect(service.activeId()).toBeUndefined();
    expect(() => service.url('/accounts')).toThrow(/No active space/);

    service.load().subscribe();
    http.expectOne('http://api.test/api/v1/spaces').flush([SHARED, PERSONAL]);

    expect(service.activeId()).toBe(5); // personal by default
    expect(service.url('/accounts')).toBe('http://api.test/api/v1/spaces/5/accounts');
    expect(service.count()).toBe(2);
  });

  it('remembers the chosen space and falls back to personal when it is gone', () => {
    const service = setUp('9');
    service.setSpaces([PERSONAL, SHARED]);
    expect(service.activeId()).toBe(9);

    service.select(5);
    expect(localStorage.getItem('pf.space')).toBe('5');
    service.select(9);
    service.setSpaces([PERSONAL]); // removed from the shared space
    expect(service.activeId()).toBe(5);
  });

  it('ignores a stored id that is not a number', () => {
    const service = setUp('abc');
    service.setSpaces([SHARED, PERSONAL]);
    expect(service.activeId()).toBe(5);
  });

  it('keeps the current list when loading fails', () => {
    const service = setUp(null);
    service.setSpaces([PERSONAL]);
    service.load().subscribe();
    http.expectOne('http://api.test/api/v1/spaces').flush(null, { status: 500, statusText: 'boom' });
    expect(service.activeId()).toBe(5);
  });

  it('inSpace keeps resources idle until both the space and their own params exist', () => {
    expect(inSpace(undefined, 3)).toBeUndefined();
    expect(inSpace(1, undefined)).toBeUndefined();
    expect(inSpace(1, 3)).toEqual({ spaceId: 1, value: 3 });
  });
});
