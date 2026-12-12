import { titleCase, typeChip, typeHeading } from './format'

// Builder note 62: Connor's rule for titles, headings, setting names and buttons.
test('a capital on each word, but not the small joining words unless first or last', () => {
  expect(titleCase('usual lengths by type')).toBe('Usual Lengths by Type')
  expect(titleCase('rest between items')).toBe('Rest Between Items')
  expect(titleCase('dates to be ready for')).toBe('Dates to Be Ready For')
  expect(titleCase('the assistant said')).toBe('The Assistant Said')
  expect(titleCase('add a tune')).toBe('Add a Tune')
  expect(titleCase('send a calendar')).toBe('Send a Calendar')
})

test('a word already capitalised, a figure, or an apostrophe is left alone', () => {
  expect(titleCase('3/4s, 6/8s, MSRs and a piobaireachd')).toBe('3/4s, 6/8s, MSRs and a Piobaireachd')
  expect(titleCase("what's new")).toBe("What's New")
  expect(titleCase('new in Birl')).toBe('New in Birl')
  expect(titleCase('2/4 march')).toBe('2/4 March')
})

test('tune types standing alone take capitals', () => {
  expect(typeChip({ name: 'slow air' })).toBe('Slow Air')
  expect(typeChip({ name: '2/4 march' })).toBe('2/4 March')
  expect(typeHeading({ name: '3/4 march' })).toBe('3/4 Marches')
  expect(typeHeading({ name: 'piobaireachd' })).toBe('Piobaireachd')
})
