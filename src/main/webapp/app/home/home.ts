import { Component, OnInit, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';

import { AccountService } from 'app/core/auth';
import { ProfileService } from 'app/layouts/profiles/profile.service';
import { TranslateDirective } from 'app/shared/language';

@Component({
  selector: 'jhi-home',
  templateUrl: './home.html',
  styleUrl: './home.scss',
  imports: [TranslateDirective, RouterLink],
})
export default class Home implements OnInit {
  public readonly account = inject(AccountService).account;

  /** B10: gli account predefiniti si suggeriscono solo fuori produzione; finché il profilo non è noto vale produzione. */
  readonly inProduction = signal(true);

  private readonly router = inject(Router);
  private readonly profileService = inject(ProfileService);

  ngOnInit(): void {
    this.profileService.getProfileInfo().subscribe(({ inProduction }) => this.inProduction.set(inProduction ?? true));
  }

  login(): void {
    this.router.navigate(['/login']);
  }
}
