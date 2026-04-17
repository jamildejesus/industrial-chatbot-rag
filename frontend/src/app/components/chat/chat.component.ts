import {
  Component,
  OnInit,
  ViewChild,
  ElementRef,
  AfterViewChecked,
  ChangeDetectorRef
} from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { MatCardModule } from '@angular/material/card';
import { MatInputModule } from '@angular/material/input';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatChipsModule } from '@angular/material/chips';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { MatExpansionModule } from '@angular/material/expansion';

import { ChatMessage, RetrievedSource } from '../../models/chat.model';
import { ChatService } from '../../services/chat.service';

@Component({
  selector: 'app-chat',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    MatCardModule,
    MatInputModule,
    MatButtonModule,
    MatIconModule,
    MatProgressSpinnerModule,
    MatChipsModule,
    MatTooltipModule,
    MatSnackBarModule,
    MatExpansionModule
  ],
  templateUrl: './chat.component.html',
  styleUrls: ['./chat.component.scss']
})
export class ChatComponent implements OnInit, AfterViewChecked {

  @ViewChild('messageContainer') private messageContainer!: ElementRef;
  @ViewChild('questionInput') private questionInput!: ElementRef;

  messages: ChatMessage[] = [];
  currentQuestion = '';
  isLoading = false;
  private shouldScroll = false;

  readonly EXAMPLES = [
    '¿Cuál es la causa de la falla en la bomba hidráulica?',
    '¿Qué hacer si el motor eléctrico se sobrecalienta?',
    '¿Por qué hay vibración excesiva en el compresor?',
    '¿Cómo resolver una fuga de aceite en la prensa hidráulica?'
  ];

  constructor(
    private chatService: ChatService,
    private snackBar: MatSnackBar,
    private cdr: ChangeDetectorRef
  ) {}

  ngOnInit(): void {
    this.addWelcomeMessage();
  }

  ngAfterViewChecked(): void {
    if (this.shouldScroll) {
      this.scrollToBottom();
      this.shouldScroll = false;
    }
  }

  private addWelcomeMessage(): void {
    this.messages.push({
      id: this.generateId(),
      role: 'assistant',
      content: `**Sistema de Asistencia Técnica Industrial**\n\nBienvenido. Soy tu asistente basado en la base de conocimiento industrial. Describe el problema que estás enfrentando y te proporcionaré una solución basada en casos documentados.\n\n_Ejemplo: "¿Por qué falla la bomba hidráulica de la línea 3?"_`,
      timestamp: new Date()
    });
  }

  sendMessage(): void {
    const question = this.currentQuestion.trim();
    if (!question || this.isLoading) return;
    if (question.length < 5) {
      this.snackBar.open('La pregunta debe tener al menos 5 caracteres', 'Cerrar', { duration: 3000 });
      return;
    }

    this.addUserMessage(question);
    this.currentQuestion = '';
    this.addLoadingMessage();
    this.isLoading = true;

    this.chatService.query(question).subscribe({
      next: (response) => {
        this.removeLoadingMessage();
        this.addAssistantMessage(response.answer, response.sources);
        this.isLoading = false;
        this.cdr.detectChanges();
      },
      error: (error: Error) => {
        this.removeLoadingMessage();
        this.addErrorMessage(error.message);
        this.isLoading = false;
        this.cdr.detectChanges();
      }
    });
  }

  useExample(example: string): void {
    this.currentQuestion = example;
    this.questionInput?.nativeElement?.focus();
  }

  clearChat(): void {
    this.messages = [];
    this.addWelcomeMessage();
  }

  onKeyDown(event: KeyboardEvent): void {
    if (event.key === 'Enter' && !event.shiftKey) {
      event.preventDefault();
      this.sendMessage();
    }
  }

  private addUserMessage(content: string): void {
    this.messages.push({
      id: this.generateId(),
      role: 'user',
      content,
      timestamp: new Date()
    });
    this.shouldScroll = true;
  }

  private addLoadingMessage(): void {
    this.messages.push({
      id: 'loading',
      role: 'assistant',
      content: '',
      timestamp: new Date(),
      isLoading: true
    });
    this.shouldScroll = true;
  }

  private removeLoadingMessage(): void {
    this.messages = this.messages.filter(m => m.id !== 'loading');
  }

  private addAssistantMessage(content: string, sources?: RetrievedSource[]): void {
    this.messages.push({
      id: this.generateId(),
      role: 'assistant',
      content,
      timestamp: new Date(),
      sources
    });
    this.shouldScroll = true;
  }

  private addErrorMessage(content: string): void {
    this.messages.push({
      id: this.generateId(),
      role: 'error',
      content,
      timestamp: new Date()
    });
    this.shouldScroll = true;
  }

  private scrollToBottom(): void {
    try {
      this.messageContainer.nativeElement.scrollTop =
        this.messageContainer.nativeElement.scrollHeight;
    } catch {}
  }

  private generateId(): string {
    return Date.now().toString(36) + Math.random().toString(36).substring(2);
  }

  formatScore(score: number): string {
    return (score * 100).toFixed(1) + '%';
  }

  getSimilarityClass(score: number): string {
    if (score >= 0.8) return 'chip-high';
    if (score >= 0.6) return 'chip-medium';
    return 'chip-low';
  }

  formatContent(content: string): string {
    return content
      .replace(/\*\*(.*?)\*\*/g, '<strong>$1</strong>')
      .replace(/^## (.*?)$/gm, '<h3>$1</h3>')
      .replace(/^# (.*?)$/gm, '<h2>$1</h2>')
      .replace(/\n/g, '<br>');
  }
}
