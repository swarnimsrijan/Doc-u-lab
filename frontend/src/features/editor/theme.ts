import { HighlightStyle, syntaxHighlighting } from '@codemirror/language'
import { EditorView } from '@codemirror/view'
import { tags as t } from '@lezer/highlight'

/**
 * The editor's look, built from the CSS variables in tokens.css so it follows the light and
 * dark themes without reconfiguring CodeMirror.
 */
const chrome = EditorView.theme({
  '&': { color: 'var(--ink)', backgroundColor: 'var(--sheet)', fontSize: '0.95rem' },
  '.cm-scroller': { fontFamily: 'var(--font-mono)', lineHeight: '1.65' },
  '.cm-content': { padding: '1.25rem 0', caretColor: 'var(--accent)' },
  '.cm-line': { padding: '0 1.5rem 0 1rem' },
  '.cm-cursor, .cm-dropCursor': { borderLeftColor: 'var(--accent)', borderLeftWidth: '2px' },
  '&.cm-focused': { outline: 'none' },
  '&.cm-focused > .cm-scroller > .cm-selectionLayer .cm-selectionBackground, .cm-selectionBackground, ::selection': {
    backgroundColor: 'var(--accent-wash) !important',
  },
  '.cm-gutters': {
    backgroundColor: 'var(--sheet)', color: 'var(--muted)', border: 'none',
    borderRight: '1px solid var(--rule)', fontSize: '0.75rem',
  },
  '.cm-lineNumbers .cm-gutterElement': { padding: '0 0.7rem 0 1rem' },
  '.cm-activeLine': { backgroundColor: 'color-mix(in srgb, var(--accent-wash) 45%, transparent)' },
  '.cm-activeLineGutter': { backgroundColor: 'transparent', color: 'var(--accent-ink)' },
  '.cm-foldPlaceholder': { backgroundColor: 'var(--paper-deep)', border: '1px solid var(--rule)', color: 'var(--muted)' },
  '.cm-matchingBracket': { backgroundColor: 'var(--live-wash)', outline: '1px solid var(--live)' },
  '.cm-tooltip': { backgroundColor: 'var(--sheet)', border: '1px solid var(--rule)', color: 'var(--ink)' },
  '.cm-panels': { backgroundColor: 'var(--paper)', color: 'var(--ink)' },
  // Other people's carets and names (y-codemirror.next).
  '.cm-ySelectionInfo': {
    fontFamily: 'var(--font-mono)', fontSize: '0.62rem', fontWeight: '600', padding: '1px 4px',
    borderRadius: '3px 3px 3px 0', opacity: '1', top: '-1.25em',
  },
})

const syntax = HighlightStyle.define([
  { tag: [t.heading1, t.heading2], color: 'var(--syn-heading)', fontWeight: '700' },
  { tag: t.heading, color: 'var(--syn-heading)', fontWeight: '600' },
  { tag: [t.keyword, t.bool, t.null, t.atom], color: 'var(--syn-keyword)' },
  { tag: [t.string, t.special(t.string)], color: 'var(--syn-string)' },
  { tag: [t.number, t.integer, t.float], color: 'var(--syn-number)' },
  { tag: [t.propertyName, t.attributeName, t.tagName, t.definition(t.propertyName)], color: 'var(--syn-property)' },
  { tag: [t.comment, t.blockComment, t.lineComment], color: 'var(--syn-comment)', fontStyle: 'italic' },
  { tag: [t.link, t.url], color: 'var(--syn-link)', textDecoration: 'underline' },
  { tag: [t.meta, t.processingInstruction, t.punctuation, t.separator], color: 'var(--syn-meta)' },
  { tag: t.emphasis, fontStyle: 'italic' },
  { tag: t.strong, fontWeight: '700' },
  { tag: t.strikethrough, textDecoration: 'line-through' },
  { tag: t.monospace, color: 'var(--syn-string)' },
  { tag: t.quote, color: 'var(--ink-soft)', fontStyle: 'italic' },
])

export const notebookTheme = [chrome, syntaxHighlighting(syntax)]
