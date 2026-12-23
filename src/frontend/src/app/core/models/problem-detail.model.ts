export interface FieldError {
  field: string;
  message: string;
}

/** RFC 9457 problem detail returned by the backend. */
export interface ProblemDetail {
  type?: string;
  title?: string;
  status: number;
  detail?: string;
  errors?: FieldError[];
}
