import { HttpClient, HttpEventType } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { filter, map, tap } from 'rxjs';
import { Api, apiUrl } from '../api/api';
import { Player } from '../models/player.model';
import { Team } from '../models/team.model';
import { VideoAsset, VideoJob, VideoReport } from '../models/video-analysis.model';

@Injectable({ providedIn: 'root' })
export class VideoAnalysisService {
  private readonly api = inject(Api);
  private readonly http = inject(HttpClient);

  assets(teamId: string) {
    return this.api.list<VideoAsset>('/videos', { teamId });
  }

  jobs(videoId: string) {
    return this.api.list<VideoJob>(`/videos/${videoId}/jobs`);
  }

  teamReports(teamId: string) {
    return this.api.list<VideoReport>('/analytics/reports', { teamId });
  }

  playerReports(playerId: string) {
    return this.api.list<VideoReport>(`/analytics/players/${playerId}/reports`);
  }

  upload(team: Team, file: File, type: string, progress: (percent: number) => void) {
    const form = new FormData();
    form.append('metadata', new Blob([JSON.stringify({
      teamId: team.id, category: team.category, title: file.name.slice(0, 200),
    })], { type: 'application/json' }));
    form.append('file', new Blob([file], { type }), file.name);
    return this.http.post<VideoAsset>(apiUrl('/videos'), form, { observe: 'events', reportProgress: true }).pipe(
      tap((event) => {
        if (event.type === HttpEventType.UploadProgress && event.total) progress(Math.round(event.loaded * 100 / event.total));
      }),
      filter((event) => event.type === HttpEventType.Response),
      map((event) => event.body!),
    );
  }

  identify(report: VideoReport, player: Player) {
    return this.api.put<VideoReport>(`/analytics/reports/${report.id}/identification`, {
      playerId: player.id,
      playerName: `${player.firstName} ${player.lastName}`,
      jerseyNumber: player.jerseyNumber,
      expectedVersion: report.version,
    });
  }

  review(report: VideoReport) {
    return this.api.post<VideoReport>(`/analytics/reports/${report.id}/review`, { expectedVersion: report.version });
  }
}
