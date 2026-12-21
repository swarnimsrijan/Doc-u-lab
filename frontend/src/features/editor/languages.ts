import type { Extension } from '@codemirror/state'
import { markdown } from '@codemirror/lang-markdown'
import { json } from '@codemirror/lang-json'
import { yaml } from '@codemirror/lang-yaml'
import { xml } from '@codemirror/lang-xml'
import type { DocumentType } from '../../api/types'

/** Syntax support per document type. Mermaid has no CodeMirror mode, so it gets Markdown's. */
export function languageFor(type: DocumentType): Extension {
  switch (type) {
    case 'MARKDOWN':
    case 'MERMAID':
      return markdown()
    case 'JSON':
      return json()
    case 'YAML':
      return yaml()
    case 'XML':
      return xml()
  }
}
