import { Injectable } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Observable, throwError } from 'rxjs';
import { catchError, timeout } from 'rxjs/operators';
import { environment } from '../../environments/environment';
import { QueryRequest, QueryResponse } from '../models/chat.model';

@Injectable({
  providedIn: 'root'
})
export class ChatService {

  private readonly apiUrl = environment.apiUrl;
  private readonly REQUEST_TIMEOUT_MS = 60000;

  constructor(private http: HttpClient) {}

  query(question: string): Observable<QueryResponse> {
    const request: QueryRequest = { question };
    return this.http.post<QueryResponse>(`${this.apiUrl}/query`, request).pipe(
      timeout(this.REQUEST_TIMEOUT_MS),
      catchError(this.handleError)
    );
  }

  triggerIngestion(): Observable<unknown> {
    return this.http.post(`${this.apiUrl}/ingest`, {}).pipe(
      timeout(300000), // 5 min timeout para ingestión
      catchError(this.handleError)
    );
  }

  private handleError(error: HttpErrorResponse): Observable<never> {
    let userMessage = 'Error de conexión con el servidor.';
    if (error.status === 400) {
      userMessage = 'La pregunta ingresada no es válida.';
    } else if (error.status === 500) {
      userMessage = 'Error interno del servidor. Intente nuevamente.';
    } else if (error.status === 0) {
      userMessage = 'No se puede conectar con el servidor. Verifique la conexión.';
    }
    return throwError(() => new Error(userMessage));
  }
}
