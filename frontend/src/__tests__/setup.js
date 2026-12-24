import '@testing-library/jest-dom'
import React from 'react'

globalThis.React = React

const storage = new Map()

globalThis.localStorage = {
  getItem(key) {
    return storage.has(key) ? storage.get(key) : null
  },
  setItem(key, value) {
    storage.set(String(key), String(value))
  },
  removeItem(key) {
    storage.delete(key)
  },
  clear() {
    storage.clear()
  },
  get length() {
    return storage.size
  },
  key(index) {
    return Array.from(storage.keys())[index] ?? null
  },
}
