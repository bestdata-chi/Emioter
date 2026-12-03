import test from 'node:test'
import assert from 'node:assert/strict'
import { placeGraphTooltip } from '../graphTooltip.ts'

const surface = { left: 100, top: 100, right: 700, bottom: 500 }
const card = { width: 260, height: 180 }

test('places a model tooltip next to the hovered node', () => {
  assert.deepEqual(placeGraphTooltip({ left: 260, right: 360, top: 260, bottom: 300 }, surface, card), { left: 270, top: 90 })
})

test('flips the tooltip to the left at the right edge', () => {
  assert.deepEqual(placeGraphTooltip({ left: 580, right: 680, top: 260, bottom: 300 }, surface, card), { left: 210, top: 90 })
})

test('places the tooltip below the node when neither side fits', () => {
  const narrow = { left: 0, top: 0, right: 320, bottom: 500 }
  assert.deepEqual(placeGraphTooltip({ left: 110, right: 210, top: 40, bottom: 80 }, narrow, card), { left: 30, top: 90 })
})
