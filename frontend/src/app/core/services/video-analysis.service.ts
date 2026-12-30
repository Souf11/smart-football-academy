import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom, timeout } from 'rxjs';
import { getAllPages } from '../api/api-page';
import { PitchCalibration, PlayerTrack, UploadMetadata, VideoAsset, VideoJob, VideoReport } from '../models/video-analysis.model';

const VIDEOS = '/api/v1/videos';
const REPORTS = '/api/v1/analytics/reports';

interface UploadSession {
  videoId: string;
  partSizeBytes: number;
}

@Injectable({ providedIn: 'root' })
export class VideoAnalysisService {
  private readonly http = inject(HttpClient);

  videos(teamId: string) { return getAllPages<VideoAsset>(this.http, VIDEOS, { teamId }); }
  jobs(id: string) { return getAllPages<VideoJob>(this.http, `${VIDEOS}/${id}/jobs`); }
  job(id: string) { return this.http.get<VideoJob>(`${VIDEOS}/jobs/${id}`); }
  playback(id: string) { return this.http.get<{ url: string }>(`${VIDEOS}/${id}/playback`); }
  delete(id: string) { return this.http.delete<void>(`${VIDEOS}/${id}`); }
  analyze(id: string) { return this.http.post<VideoJob>(`${VIDEOS}/${id}/analysis`, {}); }
  calibrate(id: string, calibration: PitchCalibration) { return this.http.put<VideoAsset>(`${VIDEOS}/${id}/calibration`, calibration); }
  tracks(jobId: string) { return this.http.get<PlayerTrack[]>(`/api/v1/analytics/jobs/${jobId}/tracks`); }
  teamReports(teamId: string) { return getAllPages<VideoReport>(this.http, REPORTS, { teamId }); }
  playerReports(id: string) { return getAllPages<VideoReport>(this.http, `/api/v1/analytics/players/${id}/reports`); }
  report(id: string) { return this.http.get<VideoReport>(`${REPORTS}/${id}`); }
  export(id: string) { return this.http.get(`${REPORTS}/${id}/export`, { responseType: 'blob' }); }

  identify(report: VideoReport, playerId: string, playerName: string, jerseyNumber: number) {
    return this.http.put<VideoReport>(`${REPORTS}/${report.id}/identification`, {
      expectedVersion: report.version, playerId, playerName, jerseyNumber,
    });
  }

  review(report: VideoReport) {
    return this.http.post<VideoReport>(`${REPORTS}/${report.id}/review`, { expectedVersion: report.version });
  }

  async upload(metadata: UploadMetadata, file: File, signal: AbortSignal, progress: (percent: number) => void): Promise<VideoAsset> {
    const types: Record<string, string> = { mp4: 'video/mp4', webm: 'video/webm', mov: 'video/quicktime' };
    const contentType = Object.values(types).includes(file.type) ? file.type : types[file.name.split('.').at(-1)?.toLowerCase() ?? ''];
    if (!contentType || file.size === 0) throw new Error('Choisissez une vidéo MP4, WebM ou MOV non vide.');

    const session = await firstValueFrom(this.http.post<UploadSession>(`${VIDEOS}/multipart-uploads`, {
      metadata, contentType, sizeBytes: file.size,
    }).pipe(timeout(30000)));
    const url = `${VIDEOS}/${session.videoId}`;
    try {
      const parts: { partNumber: number; etag: string }[] = [];
      for (let start = 0; start < file.size; start += session.partSizeBytes) {
        signal.throwIfAborted();
        const end = Math.min(start + session.partSizeBytes, file.size);
        const partNumber = parts.length + 1;
        const etag = await this.uploadPart(url, partNumber, file.slice(start, end), signal);
        parts.push({ partNumber, etag });
        progress(Math.min(99, Math.round(end * 100 / file.size)));
      }
      signal.throwIfAborted();
      return await firstValueFrom(this.http.post<VideoAsset>(`${url}/complete-multipart`, { parts }).pipe(timeout(35000)));
    } catch (error) {
      this.http.delete(`${url}/upload-session`).pipe(timeout(10000)).subscribe({ error: () => undefined });
      throw error;
    }
  }

  private async uploadPart(url: string, partNumber: number, body: Blob, signal: AbortSignal): Promise<string> {
    for (let attempt = 1; ; attempt++) {
      try {
        const part = await firstValueFrom(this.http.get<{ url: string }>(`${url}/parts/${partNumber}`).pipe(timeout(15000)));
        const response = await fetch(part.url, { method: 'PUT', body, signal });
        const etag = response.headers.get('ETag')?.replaceAll('"', '');
        if (!response.ok || !etag) throw new Error('Le stockage a refusé la partie de la vidéo.');
        return etag;
      } catch (error) {
        if (attempt >= 3 || signal.aborted) throw error;
      }
    }
  }
}
