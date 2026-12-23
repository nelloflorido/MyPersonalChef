/** Roles selectable at registration (ADMIN is rejected by the backend). */
export type UserRole = 'CLIENTE' | 'CHEF';

/** Roles that can appear in API responses. */
export type ResponseRole = UserRole | 'ADMIN';

export type ChefProfileStatus = 'INCOMPLETE' | 'PENDING_REVIEW' | 'APPROVED';

export interface ChefProfileRequest {
  displayName: string;
  city: string;
  bio: string;
  cuisines: string[];
}

export interface ChefProfileResponse {
  displayName: string;
  city: string;
  bio?: string | null;
  cuisines?: string[] | null;
  status: ChefProfileStatus;
}

export interface RegisterRequest {
  email: string;
  password: string;
  firstName: string;
  lastName: string;
  role: UserRole;
  privacyAccepted: true;
  chefProfile?: ChefProfileRequest;
}

export interface LoginRequest {
  email: string;
  password: string;
}

export interface UserResponse {
  id: string;
  email: string;
  firstName: string;
  lastName: string;
  role: ResponseRole;
  chefProfile?: ChefProfileResponse | null;
  createdAt: string;
}

export interface AuthResponse {
  accessToken: string;
  tokenType: 'Bearer';
  expiresIn: number;
  user: UserResponse;
}
