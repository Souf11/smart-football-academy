export interface Team {
  id: string;
  category: string;
  name: string;
  coachName: string;
  isOwn: boolean;
  playerCount: number;
  nextSessionLabel: string;
  nextSessionIsMatch: boolean;
}
