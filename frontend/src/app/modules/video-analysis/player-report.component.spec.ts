import { registerLocaleData } from '@angular/common';
import localeFr from '@angular/common/locales/fr';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Player } from '../../core/models/player.model';
import { VideoReport } from '../../core/models/video-analysis.model';
import { PlayerReportComponent } from './player-report.component';

registerLocaleData(localeFr);

function report(stats: Partial<VideoReport['stats']> = {}, rest: Partial<VideoReport> = {}): VideoReport {
  return {
    id: 'r1', jobId: 'j1', videoId: 'v1', teamId: 't1', matchId: null, category: 'U15', matchLabel: 'Match', completedAt: '2026-12-30T10:00:00Z',
    reviewedByCoach: false, identificationValidated: false, modelVersion: 'm', version: 0, calibrated: true, videoSeconds: 60, analysedSeconds: 60,
    stats: {
      playerId: 'unknown', jerseyNumber: 4, playerName: 'Joueur détecté 4', distanceKm: 0.12, sprints: 1, topSpeedKmh: 24.3, avgSpeedKmh: 7.2,
      highIntensityKm: 0.02, observedSeconds: 60, passes: null, shots: null, teamPossessionPct: null, teamGroup: 'A', shirtColour: '#ffffff',
      thumbnail: null, confidence: 0.8, heatZones: [], aiSummary: '', ...stats,
    }, ...rest,
  };
}

describe('PlayerReportComponent', () => {
  let fixture: ComponentFixture<PlayerReportComponent>;
  const text = () => (fixture.nativeElement as HTMLElement).textContent ?? '';
  const show = (inputs: Record<string, unknown>) => {
    Object.entries(inputs).forEach(([name, value]) => fixture.componentRef.setInput(name, value));
    fixture.detectChanges();
  };

  beforeEach(() => { fixture = TestBed.createComponent(PlayerReportComponent); });

  it('says a metric was not measured instead of showing zero', () => {
    show({ report: report({ distanceKm: null, topSpeedKmh: null, sprints: null, avgSpeedKmh: null, highIntensityKm: null }, { calibrated: false }), canCalibrate: true });
    expect(text()).toContain('Distances et vitesses non mesurées');
    expect(text()).toContain('Les passes et les tirs ne sont pas mesurés');
    expect(text()).not.toContain('Possession');
    expect(text()).toContain('Repérer le terrain');
  });

  it('does not present the automatic number as the player\'s shirt number', () => {
    show({ report: report() });
    expect(text()).not.toContain('N° 4');
    expect(text()).toContain('Joueur à identifier');
  });

  it('fills in the shirt number and only offers publishing after identification', () => {
    const player = { id: 'p1', firstName: 'Youssef', lastName: 'A', jerseyNumber: 10 } as Player;
    const identified = jasmine.createSpy('identify');
    fixture.componentInstance.identify.subscribe(identified);
    show({ report: report(), players: [player], canReview: true });
    expect(text()).not.toContain('Publier pour la famille');
    fixture.componentInstance.choose('p1');
    fixture.componentInstance.submit();
    expect(identified).toHaveBeenCalledOnceWith({ player, jersey: 10 });
    show({ report: report({ playerId: 'p1' }, { identificationValidated: true }) });
    expect(text()).toContain('Publier pour la famille');
  });
});
