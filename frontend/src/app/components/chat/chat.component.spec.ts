import { ComponentFixture, TestBed, fakeAsync, tick } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { of, throwError } from 'rxjs';
import { ChatComponent } from './chat.component';
import { ChatService } from '../../services/chat.service';
import { MatSnackBar } from '@angular/material/snack-bar';
import { QueryResponse } from '../../models/chat.model';

describe('ChatComponent', () => {
  let component: ChatComponent;
  let fixture: ComponentFixture<ChatComponent>;
  let mockChatService: jasmine.SpyObj<ChatService>;
  let mockSnackBar: jasmine.SpyObj<MatSnackBar>;

  const mockQueryResponse: QueryResponse = {
    answer: '## 1. Problema Identificado\nFalla detectada en sistema hidráulico.',
    sources: [
      { problema: 'Falla en bomba hidráulica', similarityScore: 0.88 }
    ],
    found: true,
    timestamp: new Date().toISOString()
  };

  beforeEach(async () => {
    mockChatService = jasmine.createSpyObj('ChatService', ['query', 'triggerIngestion']);
    mockSnackBar = jasmine.createSpyObj('MatSnackBar', ['open']);

    await TestBed.configureTestingModule({
      imports: [ChatComponent, NoopAnimationsModule],
      providers: [
        { provide: ChatService, useValue: mockChatService },
        { provide: MatSnackBar, useValue: mockSnackBar }
      ]
    }).compileComponents();

    fixture = TestBed.createComponent(ChatComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create component', () => {
    expect(component).toBeTruthy();
  });

  it('should show welcome message on init', () => {
    expect(component.messages.length).toBe(1);
    expect(component.messages[0].role).toBe('assistant');
    expect(component.messages[0].content).toContain('Base de Conocimiento');
  });

  it('should not send empty message', () => {
    component.currentQuestion = '';
    component.sendMessage();
    expect(mockChatService.query).not.toHaveBeenCalled();
  });

  it('should show snackbar for very short questions', () => {
    component.currentQuestion = 'abc';
    component.sendMessage();
    expect(mockSnackBar.open).toHaveBeenCalled();
    expect(mockChatService.query).not.toHaveBeenCalled();
  });

  it('should add user message and call service on valid question', fakeAsync(() => {
    mockChatService.query.and.returnValue(of(mockQueryResponse));
    const question = '¿Por qué falla la bomba hidráulica?';
    component.currentQuestion = question;

    component.sendMessage();
    tick();

    const userMessages = component.messages.filter(m => m.role === 'user');
    expect(userMessages.length).toBe(1);
    expect(userMessages[0].content).toBe(question);
    expect(mockChatService.query).toHaveBeenCalledWith(question);
  }));

  it('should clear input after sending message', fakeAsync(() => {
    mockChatService.query.and.returnValue(of(mockQueryResponse));
    component.currentQuestion = '¿Por qué falla la bomba hidráulica?';

    component.sendMessage();
    tick();

    expect(component.currentQuestion).toBe('');
  }));

  it('should add assistant response after successful query', fakeAsync(() => {
    mockChatService.query.and.returnValue(of(mockQueryResponse));
    component.currentQuestion = '¿Cuál es el problema del motor?';

    component.sendMessage();
    tick();
    fixture.detectChanges();

    const assistantMessages = component.messages.filter(m => m.role === 'assistant' && !m.isLoading);
    expect(assistantMessages.length).toBe(2); // welcome + response
    const lastMessage = assistantMessages[assistantMessages.length - 1];
    expect(lastMessage.content).toBe(mockQueryResponse.answer);
    expect(lastMessage.sources).toBeDefined();
    expect(lastMessage.sources!.length).toBe(1);
  }));

  it('should add error message on service failure', fakeAsync(() => {
    mockChatService.query.and.returnValue(
      throwError(() => new Error('Error de conexión con el servidor.'))
    );
    component.currentQuestion = '¿Por qué hay vibración en el compresor?';

    component.sendMessage();
    tick();
    fixture.detectChanges();

    const errorMessages = component.messages.filter(m => m.role === 'error');
    expect(errorMessages.length).toBe(1);
    expect(errorMessages[0].content).toContain('Error de conexión');
  }));

  it('should disable send button while loading', fakeAsync(() => {
    mockChatService.query.and.returnValue(of(mockQueryResponse));
    component.currentQuestion = '¿Por qué falla la bomba hidráulica?';

    component.sendMessage();

    expect(component.isLoading).toBeTrue();
    tick();
    expect(component.isLoading).toBeFalse();
  }));

  it('should clear messages and show welcome on clearChat', fakeAsync(() => {
    mockChatService.query.and.returnValue(of(mockQueryResponse));
    component.currentQuestion = 'Primera pregunta de prueba';
    component.sendMessage();
    tick();

    component.clearChat();

    expect(component.messages.length).toBe(1);
    expect(component.messages[0].role).toBe('assistant');
  }));

  it('should set question from example', () => {
    const example = EXAMPLES[0];
    component.useExample(example);
    expect(component.currentQuestion).toBe(example);
  });

  it('should format score correctly', () => {
    expect(component.formatScore(0.923)).toBe('92.3%');
    expect(component.formatScore(1.0)).toBe('100.0%');
    expect(component.formatScore(0.5)).toBe('50.0%');
  });

  it('should not send when isLoading is true', () => {
    component.isLoading = true;
    component.currentQuestion = '¿Por qué falla la bomba?';
    component.sendMessage();
    expect(mockChatService.query).not.toHaveBeenCalled();
  });
});

const EXAMPLES = [
  '¿Cuál es la causa de la falla en la bomba hidráulica?',
  '¿Qué hacer si el motor eléctrico se sobrecalienta?'
];
