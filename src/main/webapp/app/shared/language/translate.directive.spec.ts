import { beforeEach, describe, expect, it, vi } from 'vitest';
import { Component } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { TranslateService, provideTranslateService } from '@ngx-translate/core';

import TranslateDirective from './translate.directive';

@Component({
  imports: [TranslateDirective],
  template: `<div jhiTranslate="test"></div>`,
})
class TestTranslateDirective {}

@Component({
  imports: [TranslateDirective],
  template: `<div jhiTranslate="test" [translateValues]="{ id: value }"></div>`,
})
class TestTranslateValuesDirective {
  value = '<img src="x" onerror="alert(1)"><script>alert(2)</script>';
}

describe('TranslateDirective Tests', () => {
  let fixture: ComponentFixture<TestTranslateDirective>;
  let translateService: TranslateService;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideTranslateService()],
    });
  });

  beforeEach(() => {
    translateService = TestBed.inject(TranslateService);
    fixture = TestBed.createComponent(TestTranslateDirective);
  });

  it('should change HTML', () => {
    const spy = vi.spyOn(translateService, 'get');

    fixture.detectChanges();

    expect(spy).toHaveBeenCalled();
  });

  it('should remove scripts from the values and keep the markup of the translation', () => {
    translateService.setTranslation('en', { test: '<strong>Delete</strong> {{ id }}? <a href="/help" class="alert-link">Help</a>' });
    translateService.use('en');
    const valuesFixture = TestBed.createComponent(TestTranslateValuesDirective);

    valuesFixture.detectChanges();

    const element: HTMLElement = valuesFixture.nativeElement.querySelector('div');
    expect(element.querySelector('img')).not.toBeNull();
    expect(element.querySelector('[onerror]')).toBeNull();
    expect(element.querySelector('script')).toBeNull();
    expect(element.querySelector('strong')?.textContent).toBe('Delete');
    expect(element.querySelector('a.alert-link')?.getAttribute('href')).toBe('/help');
  });
});
