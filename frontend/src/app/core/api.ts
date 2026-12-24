import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import {
  Board, Campaign, Condition, Creature, Display, Mode, MovePreview, Scene, SceneRequest, TokenRequest,
} from './models';

/** Só conversa com a API; nenhum estado de tela mora aqui. */
@Injectable({ providedIn: 'root' })
export class Api {
  private readonly http = inject(HttpClient);

  campaigns(): Observable<Campaign[]> {
    return this.http.get<Campaign[]>('/api/v1/campaigns');
  }
  campaign(id: string): Observable<Campaign> {
    return this.http.get<Campaign>(`/api/v1/campaigns/${id}`);
  }
  createCampaign(name: string): Observable<Campaign> {
    return this.http.post<Campaign>('/api/v1/campaigns', { name });
  }

  scenes(campaignId: string): Observable<Scene[]> {
    return this.http.get<Scene[]>(`/api/v1/campaigns/${campaignId}/scenes`);
  }
  createScene(campaignId: string, scene: SceneRequest): Observable<Scene> {
    return this.http.post<Scene>(`/api/v1/campaigns/${campaignId}/scenes`, scene);
  }
  updateScene(id: string, scene: SceneRequest): Observable<Board> {
    return this.http.put<Board>(this.scene(id), scene);
  }
  deleteScene(id: string): Observable<void> {
    return this.http.delete<void>(this.scene(id));
  }

  board(sceneId: string): Observable<Board> {
    return this.http.get<Board>(this.scene(sceneId));
  }
  display(sceneId: string): Observable<Display> {
    return this.http.get<Display>(`${this.scene(sceneId)}/display`);
  }
  undo(sceneId: string): Observable<Board> {
    return this.http.post<Board>(`${this.scene(sceneId)}/undo`, null);
  }

  createToken(sceneId: string, sheet: TokenRequest, x: number, y: number): Observable<Board> {
    return this.http.post<Board>(`${this.scene(sceneId)}/tokens`, { sheet, x, y });
  }
  editToken(sceneId: string, tokenId: string, sheet: TokenRequest): Observable<Board> {
    return this.http.put<Board>(this.token(sceneId, tokenId), sheet);
  }
  deleteToken(sceneId: string, tokenId: string): Observable<Board> {
    return this.http.delete<Board>(this.token(sceneId, tokenId));
  }
  hitPoints(sceneId: string, tokenId: string, delta: number): Observable<Board> {
    return this.http.post<Board>(`${this.token(sceneId, tokenId)}/hit-points`, { delta });
  }
  setConditions(sceneId: string, tokenId: string, conditions: string[]): Observable<Board> {
    return this.http.put<Board>(`${this.token(sceneId, tokenId)}/conditions`, { conditions });
  }

  previewMove(sceneId: string, tokenId: string, x: number, y: number, mode: Mode): Observable<MovePreview> {
    return this.http.post<MovePreview>(`${this.token(sceneId, tokenId)}/position/preview`, { x, y, mode });
  }
  move(sceneId: string, tokenId: string, x: number, y: number, mode: Mode): Observable<Board> {
    return this.http.patch<Board>(`${this.token(sceneId, tokenId)}/position`, { x, y, mode });
  }

  startCombat(sceneId: string, initiatives: Record<string, number>): Observable<Board> {
    return this.http.post<Board>(`${this.scene(sceneId)}/combat/start`, { initiatives });
  }
  nextTurn(sceneId: string): Observable<Board> {
    return this.http.post<Board>(`${this.scene(sceneId)}/combat/next-turn`, null);
  }
  endCombat(sceneId: string): Observable<Board> {
    return this.http.post<Board>(`${this.scene(sceneId)}/combat/end`, null);
  }

  conditions(): Observable<Condition[]> {
    return this.http.get<Condition[]>('/api/v1/conditions');
  }
  bestiary(): Observable<Creature[]> {
    return this.http.get<Creature[]>('/api/v1/bestiary');
  }
  upload(file: File): Observable<string> {
    const body = new FormData();
    body.append('file', file);
    return this.http.post<{ id: string }>('/api/v1/assets', body).pipe(map((r) => r.id));
  }

  private scene(id: string): string {
    return `/api/v1/scenes/${id}`;
  }
  private token(sceneId: string, tokenId: string): string {
    return `${this.scene(sceneId)}/tokens/${tokenId}`;
  }
}

export const assetUrl = (id: string): string => `/api/v1/assets/${id}`;

export function errorMessage(e: unknown): string {
  if (e instanceof HttpErrorResponse) {
    if (e.error?.detail) {
      return e.error.detail;
    }
    if (e.status === 413) {
      return 'A imagem passa do limite de 20 MB.';
    }
    if (e.status === 0 || e.status >= 502) {
      return 'Sem conexão com o servidor. Confira se o backend está no ar e tente de novo.';
    }
  }
  return 'O servidor não conseguiu concluir a ação. Tente de novo.';
}
