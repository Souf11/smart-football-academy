export interface TeamInput {
  branchId: string;
  coachId: string | null;
  name: string;
  category: string;
  season: string;
  version?: number;
}

export interface Team extends TeamInput {
  id: string;
  version: number;
  isOwn: boolean;
}

export interface Branch {
  id: string;
  name: string;
  city: string;
  address: string;
}

export interface Coach {
  id: string;
  branchId: string;
  firstName: string;
  lastName: string;
}
