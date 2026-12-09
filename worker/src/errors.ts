// Errors the worker returns. `code` is a stable key the ingest Edge Function
// maps to poster-facing text; `message` is for logs and debugging.
export class WorkerError extends Error {
  readonly code: string;
  readonly status: number;

  constructor(code: string, message: string, status = 422) {
    super(message);
    this.code = code;
    this.status = status;
  }
}
