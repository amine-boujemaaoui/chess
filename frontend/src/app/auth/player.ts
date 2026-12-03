export interface Player {
  id: number;
  username: string;
  role: 'PLAYER' | 'ADMIN';
  rating: number;
  gamesPlayed: number;
  createdAt: string;
}

export interface TokenResponse {
  accessToken: string;
  tokenType: string;
  expiresIn: number;
}
