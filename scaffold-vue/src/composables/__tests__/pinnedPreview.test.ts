import test from 'node:test'
import assert from 'node:assert/strict'
import { usePinnedPreview } from '../pinnedPreview.ts'

test('keeps the clicked model visible while the pointer moves away or over another model', () => {
  const preview = usePinnedPreview()
  preview.hover(1)
  preview.pin(1)
  preview.hover(null)
  assert.equal(preview.activeId.value, 1)
  preview.hover(2)
  assert.equal(preview.activeId.value, 1)
})

test('closes a pinned model on outside click and restores ordinary hover behavior', () => {
  const preview = usePinnedPreview()
  preview.hover(1)
  preview.pin(1)
  preview.dismiss()
  assert.equal(preview.activeId.value, null)
  preview.hover(2)
  assert.equal(preview.activeId.value, 2)
})

test('clicking another model does not replace an already pinned model', () => {
  const preview = usePinnedPreview()
  preview.pin(1)
  preview.pin(2)
  assert.equal(preview.activeId.value, 1)
})
