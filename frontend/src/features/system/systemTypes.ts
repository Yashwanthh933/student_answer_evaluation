export interface ModelOption {
  id: string;
  provider: string;
  modelName: string;
  endpoint: string;
  apiKeyEnv: string;
  canReadImages: boolean;
  apiKeyPresent: boolean;
  apiKeyPreview: string | null;
}

export interface ModelSettings {
  models: ModelOption[];
  selectedModelId: string | null;
}

export interface RuntimeStatus {
  uptimeMillis: number;
  heapUsedBytes: number;
  heapCommittedBytes: number;
  heapMaxBytes: number;
  availableProcessors: number;
}

export interface HealthStatus {
  status: string;
  components?: { db?: { status: string } };
}
