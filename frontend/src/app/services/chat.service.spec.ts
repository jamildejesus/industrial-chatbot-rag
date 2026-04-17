import { TestBed } from '@angular/core/testing';
import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { ChatService } from './chat.service';
import { QueryResponse } from '../models/chat.model';
import { environment } from '../../environments/environment';

describe('ChatService', () => {
  let service: ChatService;
  let httpMock: HttpTestingController;

  const mockResponse: QueryResponse = {
    answer: '## 1. Problema Identificado\nFalla en bomba hidráulica',
    sources: [{ problema: 'Falla en bomba hidráulica', similarityScore: 0.92 }],
    found: true,
    timestamp: new Date().toISOString()
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [HttpClientTestingModule],
      providers: [ChatService]
    });
    service = TestBed.inject(ChatService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('should be created', () => {
    expect(service).toBeTruthy();
  });

  it('should POST to /api/query with correct body', () => {
    const question = '¿Por qué falla la bomba hidráulica?';

    service.query(question).subscribe(response => {
      expect(response).toEqual(mockResponse);
      expect(response.found).toBeTrue();
      expect(response.sources.length).toBe(1);
    });

    const req = httpMock.expectOne(`${environment.apiUrl}/query`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ question });
    req.flush(mockResponse);
  });

  it('should handle 400 Bad Request with user-friendly message', () => {
    service.query('?').subscribe({
      error: (err: Error) => {
        expect(err.message).toContain('no es válida');
      }
    });

    const req = httpMock.expectOne(`${environment.apiUrl}/query`);
    req.flush({ message: 'Bad Request' }, { status: 400, statusText: 'Bad Request' });
  });

  it('should handle 500 Internal Server Error with user-friendly message', () => {
    service.query('pregunta válida test').subscribe({
      error: (err: Error) => {
        expect(err.message).toContain('Error interno del servidor');
      }
    });

    const req = httpMock.expectOne(`${environment.apiUrl}/query`);
    req.flush({ message: 'Internal Error' }, { status: 500, statusText: 'Internal Server Error' });
  });

  it('should handle network error with connection message', () => {
    service.query('pregunta de prueba test').subscribe({
      error: (err: Error) => {
        expect(err.message).toContain('No se puede conectar');
      }
    });

    const req = httpMock.expectOne(`${environment.apiUrl}/query`);
    req.error(new ProgressEvent('network error'));
  });

  it('should POST to /api/ingest for ingestion', () => {
    service.triggerIngestion().subscribe(response => {
      expect(response).toBeTruthy();
    });

    const req = httpMock.expectOne(`${environment.apiUrl}/ingest`);
    expect(req.request.method).toBe('POST');
    req.flush({ status: 'SUCCESS', totalRecords: 25 });
  });
});
