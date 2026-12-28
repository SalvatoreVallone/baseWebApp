import { Component, OnInit, Signal, computed, inject, signal } from '@angular/core';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { Router, RouterLink, RouterLinkActive } from '@angular/router';

import { FontAwesomeModule } from '@fortawesome/angular-fontawesome';
import { NgbCollapse } from '@ng-bootstrap/ng-bootstrap/collapse';
import { NgbDropdown, NgbDropdownMenu, NgbDropdownToggle } from '@ng-bootstrap/ng-bootstrap/dropdown';
import { TranslateService } from '@ngx-translate/core';
import { switchMap } from 'rxjs';
import { environment } from 'environments/environment';

import { ManagementEndpointsService, isAdminPageAvailable } from 'app/admin/management-endpoints.service';
import { MANAGE_USERS_PERMISSION } from 'app/admin/roles/role.model';
import { LANGUAGES } from 'app/config';
import { AccountService, StateStorageService } from 'app/core/auth';
import { ProfileService } from 'app/layouts/profiles/profile.service';
import { LoginService } from 'app/login/login.service';
import { HasAnyAuthorityDirective } from 'app/shared/auth';
import { Authority } from 'app/shared/jhipster/constants';
import { FindLanguageFromKeyPipe, TranslateDirective } from 'app/shared/language';

import ActiveMenuDirective from './active-menu.directive';

@Component({
  selector: 'jhi-navbar',
  templateUrl: './navbar.html',
  styleUrl: './navbar.scss',
  imports: [
    RouterLink,
    RouterLinkActive,
    FontAwesomeModule,
    NgbCollapse,
    NgbDropdown,
    NgbDropdownMenu,
    NgbDropdownToggle,
    HasAnyAuthorityDirective,
    ActiveMenuDirective,
    FindLanguageFromKeyPipe,
    TranslateDirective,
  ],
})
export default class Navbar implements OnInit {
  readonly inProduction = signal(true);
  readonly isNavbarCollapsed = signal(true);
  readonly languages = LANGUAGES;
  readonly openAPIEnabled = signal(false);
  readonly version: string;
  readonly account = inject(AccountService).account;
  readonly managesUsers = computed(
    () => this.accountService.hasPermission(MANAGE_USERS_PERMISSION) && !this.accountService.hasAnyAuthority(Authority.ADMIN),
  );
  // B4d: voci di Amministrazione mostrate solo se il deploy espone gli endpoint dell'actuator che
  // usano (discovery di /management, letta solo per ROLE_ADMIN e di nuovo a ogni cambio di account).
  readonly managementEndpoints: Signal<ReadonlySet<string>>;
  readonly adminPages = computed(() => {
    const endpoints = this.managementEndpoints();
    return {
      metrics: isAdminPageAvailable('metrics', endpoints),
      configuration: isAdminPageAvailable('configuration', endpoints),
      logs: isAdminPageAvailable('logs', endpoints),
      docs: this.openAPIEnabled() && isAdminPageAvailable('docs', endpoints),
    };
  });

  private readonly accountService = inject(AccountService);
  private readonly loginService = inject(LoginService);
  private readonly translateService = inject(TranslateService);
  private readonly stateStorageService = inject(StateStorageService);
  private readonly profileService = inject(ProfileService);
  private readonly router = inject(Router);
  private readonly managementEndpointsService = inject(ManagementEndpointsService);

  constructor() {
    const { VERSION } = environment;
    if (VERSION) {
      this.version = VERSION.toLowerCase().startsWith('v') ? VERSION : `v${VERSION}`;
    } else {
      this.version = '';
    }
    this.managementEndpoints = toSignal(
      toObservable(this.account).pipe(switchMap(() => this.managementEndpointsService.exposedEndpoints())),
      {
        initialValue: new Set<string>(),
      },
    );
  }

  ngOnInit(): void {
    this.profileService.getProfileInfo().subscribe(profileInfo => {
      this.inProduction.set(profileInfo.inProduction ?? true);
      this.openAPIEnabled.set(profileInfo.openAPIEnabled ?? false);
    });
  }

  changeLanguage(languageKey: string): void {
    this.stateStorageService.storeLocale(languageKey);
    this.translateService.use(languageKey);
  }

  collapseNavbar(): void {
    this.isNavbarCollapsed.set(true);
  }

  login(): void {
    this.router.navigate(['/login']);
  }

  logout(): void {
    this.collapseNavbar();
    this.loginService.logout();
    this.router.navigate(['']);
  }
}
