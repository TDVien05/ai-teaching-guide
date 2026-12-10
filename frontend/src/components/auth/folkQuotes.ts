export interface FolkQuote {
  /** One entry per printed line. */
  lines: string[];
  /** "Ca dao" or "Tục ngữ". */
  kind: string;
}

/** Traditional public-domain sayings shown on the sign-in and sign-up screens. */
export const FOLK_QUOTES: FolkQuote[] = [
  { lines: ['Công cha như núi Thái Sơn,', 'Nghĩa mẹ như nước trong nguồn chảy ra.'], kind: 'Ca dao' },
  { lines: ['Một cây làm chẳng nên non,', 'Ba cây chụm lại nên hòn núi cao.'], kind: 'Ca dao' },
  { lines: ['Bầu ơi thương lấy bí cùng,', 'Tuy rằng khác giống nhưng chung một giàn.'], kind: 'Ca dao' },
  { lines: ['Có công mài sắt, có ngày nên kim.'], kind: 'Tục ngữ' },
  { lines: ['Gần mực thì đen, gần đèn thì sáng.'], kind: 'Tục ngữ' },
];

/** Random index in [0, length). */
export function randomIndex(length: number): number {
  return Math.floor(Math.random() * length);
}
