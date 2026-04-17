export interface QueryRequest {
  question: string;
}

export interface RetrievedSource {
  problema: string;
  similarityScore: number;
}

export interface QueryResponse {
  answer: string;
  sources: RetrievedSource[];
  found: boolean;
  timestamp: string;
}

export interface ChatMessage {
  id: string;
  role: 'user' | 'assistant' | 'error';
  content: string;
  timestamp: Date;
  sources?: RetrievedSource[];
  isLoading?: boolean;
}
