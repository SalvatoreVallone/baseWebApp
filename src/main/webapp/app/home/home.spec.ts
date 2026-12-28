import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router } from '@angular/router';

import { provideTranslateService } from '@ngx-translate/core';
import { NEVER, Observable, of } from 'rxjs';

import { AccountService } from 'app/core/auth';
import { ProfileInfo } from 'app/layouts/profiles/profile-info.model';
import { ProfileService } from 'app/layouts/profiles/profile.service';

import Home from './home';

describe('Home Component', () => {
  let comp: Home;
  let fixture: ComponentFixture<Home>;
  let mockRouter: Router;

  const getProfileInfo = vi.fn<() => Observable<ProfileInfo>>();

  beforeEach(() => {
    getProfileInfo.mockReturnValue(NEVER);
    TestBed.configureTestingModule({
      providers: [
        provideTranslateService(),
        { provide: ProfileService, useValue: { getProfileInfo } },
        {
          provide: AccountService,
        },
        {
          provide: ActivatedRoute,
          useValue: {},
        },
      ],
    });
  });

  beforeEach(() => {
    fixture = TestBed.createComponent(Home);
    comp = fixture.componentInstance;

    mockRouter = TestBed.inject(Router);
    vi.spyOn(mockRouter, 'navigate');
  });

  describe('login', () => {
    it('should navigate to /login on login', () => {
      // WHEN
      comp.login();

      // THEN
      expect(mockRouter.navigate).toHaveBeenCalledWith(['/login']);
    });
  });

  describe('default accounts hint (B10)', () => {
    const hint = '[jhiTranslate="global.messages.info.authenticated.suffix"]';
    const signIn = '[data-cy="signIn"]';

    const render = (profileInfo: Observable<ProfileInfo>): HTMLElement => {
      getProfileInfo.mockReturnValue(profileInfo);
      fixture.detectChanges();
      return fixture.nativeElement as HTMLElement;
    };

    it.each([
      ['in production', of({ activeProfiles: ['prod'], inProduction: true })],
      ['before the profile is known', NEVER],
      ['when the server does not tell the profile', of({})],
    ])('should show only the sign in link %s', (_, profileInfo) => {
      const page = render(profileInfo);

      expect(page.querySelector(hint)).toBeNull();
      expect(page.querySelector(signIn)).not.toBeNull();
    });

    it('should show the default accounts outside production', () => {
      const page = render(of({ activeProfiles: ['dev'], inProduction: false }));

      expect(page.querySelector(hint)).not.toBeNull();
      expect(page.querySelector(signIn)).toBeNull();
    });
  });
});
