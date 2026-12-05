import { longDate, minutesAndSeconds, nightsInARow, sinceLastPlayed, today, typeChip, typeHeading } from './format'

test('times are minutes and seconds', () => {
  expect(minutesAndSeconds(65)).toBe('1:05')
  expect(minutesAndSeconds(1730)).toBe('28:50')
  expect(minutesAndSeconds(4500)).toBe('75:00')
})

test('dates read as a piper would say them', () => {
  expect(longDate('2026-12-05')).toBe('Saturday 5 December')
  expect(today(new Date(2026, 11, 5, 23, 59))).toBe('2026-12-05')
})

test('when a tune was last played', () => {
  expect(sinceLastPlayed(null, '2026-12-05')).toBe('not played yet')
  expect(sinceLastPlayed('2026-12-05', '2026-12-05')).toBe('today')
  expect(sinceLastPlayed('2026-12-04', '2026-12-05')).toBe('yesterday')
  expect(sinceLastPlayed('2026-12-03', '2026-12-05')).toBe('2 days ago')
})

test('streaks', () => {
  expect(nightsInARow(1)).toBe('1 night in a row')
  expect(nightsInARow(12)).toBe('12 nights in a row')
})

test('type names: sentence case on a chip, plural in a heading; a leading figure stays as it is', () => {
  expect(typeChip({ name: 'strathspey' })).toBe('Strathspey')
  expect(typeChip({ name: '3/4 march' })).toBe('3/4 march')
  expect(typeHeading({ name: 'reel' })).toBe('Reels')
  expect(typeHeading({ name: '2/4 march' })).toBe('2/4 marches')
  expect(typeHeading({ name: 'slow air' })).toBe('Slow airs')
  // Pipers say "piobaireachd" for one or many.
  expect(typeHeading({ name: 'piobaireachd' })).toBe('Piobaireachd')
})
