export interface InlineTextSegment {
  type: 'text' | 'bold';
  text: string;
}

export type AdvisorBlock =
  | {
      type: 'heading';
      level: 1 | 2 | 3;
      segments: InlineTextSegment[];
      text: string;
    }
  | {
      type: 'paragraph';
      lines: InlineTextSegment[][];
    }
  | {
      type: 'list';
      ordered: boolean;
      items: InlineTextSegment[][];
    };

const UPPERCASE_ACRONYMS = new Set(['AI', 'EMI', 'INR', 'IQR', 'Q&A', 'ROI', 'BHK']);

const BRACKETED_SECTION_PATTERN =
  /^(?:\*\*)?\[([A-Za-z0-9][A-Za-z0-9\s\-/&]{1,64})\](?:\*\*)?(?:\s*[:\-–—]\s*(.*))?$/;

const HEADING_PATTERN = /^(#{1,3})\s+(.+)$/;
const BULLET_PATTERN = /^[-*•]\s+(.+)$/;
const ORDERED_PATTERN = /^\d+[.)]\s+(.+)$/;

/**
 * Formats an ALL-CAPS section label cleanly into Title Case while preserving acronyms.
 */
function formatSectionLabel(rawLabel: string): string {
  const cleaned = rawLabel.replace(/\s+/g, ' ').trim();
  if (!cleaned) {
    return '';
  }

  // Only normalize casing when label contains uppercase words with no lowercase characters
  if (/[a-z]/.test(cleaned)) {
    return cleaned;
  }

  return cleaned
    .split(' ')
    .map((word) => {
      if (UPPERCASE_ACRONYMS.has(word.toUpperCase())) {
        return word.toUpperCase();
      }
      if (word.includes('-')) {
        return word
          .split('-')
          .map((part) =>
            UPPERCASE_ACRONYMS.has(part.toUpperCase())
              ? part.toUpperCase()
              : part.charAt(0).toUpperCase() + part.slice(1).toLowerCase()
          )
          .join('-');
      }
      return word.charAt(0).toUpperCase() + word.slice(1).toLowerCase();
    })
    .join(' ');
}

function unwrapOuterBold(text: string): string {
  const trimmed = text.trim();
  if (trimmed.startsWith('**') && trimmed.endsWith('**') && trimmed.length > 4) {
    const inner = trimmed.slice(2, -2);
    if (!inner.includes('**')) {
      return inner.trim();
    }
  }
  return trimmed;
}

/**
 * Splits a line into safe inline text and **bold** spans without HTML evaluation.
 * Unmatched '**' markers are preserved literally as plain text.
 */
export function parseInlineSegments(input: string): InlineTextSegment[] {
  if (!input) {
    return [];
  }

  const segments: InlineTextSegment[] = [];
  const boldPattern = /\*\*([^\n*]+?(?:\*[^\n*]+?)*)\*\*/g;
  let lastIndex = 0;
  let match: RegExpExecArray | null;

  while ((match = boldPattern.exec(input)) !== null) {
    if (match.index > lastIndex) {
      segments.push({
        type: 'text',
        text: input.slice(lastIndex, match.index),
      });
    }
    const boldContent = match[1];
    if (boldContent.trim().length > 0) {
      segments.push({
        type: 'bold',
        text: boldContent,
      });
    } else {
      segments.push({
        type: 'text',
        text: match[0],
      });
    }
    lastIndex = boldPattern.lastIndex;
  }

  if (lastIndex < input.length) {
    segments.push({
      type: 'text',
      text: input.slice(lastIndex),
    });
  }

  return segments.length > 0 ? segments : [{ type: 'text', text: input }];
}

/**
 * Parses LLM or rule-based advisory prose into safe structural blocks:
 * headings, bullet/ordered lists, paragraphs, and cleaned bracketed section labels.
 */
export function parseAdvisorResponse(rawText: string | null | undefined): AdvisorBlock[] {
  if (!rawText || !rawText.trim()) {
    return [];
  }

  const normalized = rawText.replace(/\r\n?/g, '\n');
  const rawLines = normalized.split('\n');
  const blocks: AdvisorBlock[] = [];

  let currentParagraphLines: InlineTextSegment[][] = [];
  let currentList: { ordered: boolean; items: InlineTextSegment[][] } | null = null;
  let lastHeadingKey = '';

  const flushParagraph = () => {
    if (currentParagraphLines.length > 0) {
      blocks.push({
        type: 'paragraph',
        lines: currentParagraphLines,
      });
      currentParagraphLines = [];
    }
  };

  const flushList = () => {
    if (currentList && currentList.items.length > 0) {
      blocks.push({
        type: 'list',
        ordered: currentList.ordered,
        items: currentList.items,
      });
      currentList = null;
    }
  };

  const pushHeading = (level: 1 | 2 | 3, labelText: string) => {
    const cleaned = formatSectionLabel(unwrapOuterBold(labelText));
    if (!cleaned) {
      return;
    }
    const key = cleaned.toLowerCase();
    if (key === lastHeadingKey) {
      return;
    }
    flushParagraph();
    flushList();
    blocks.push({
      type: 'heading',
      level,
      segments: parseInlineSegments(cleaned),
      text: cleaned,
    });
    lastHeadingKey = key;
  };

  const pushParagraphLine = (lineText: string) => {
    const trimmedLine = lineText.trim();
    if (!trimmedLine) {
      return;
    }
    flushList();
    lastHeadingKey = '';
    currentParagraphLines.push(parseInlineSegments(trimmedLine));
  };

  for (const line of rawLines) {
    const trimmed = line.trim();

    if (!trimmed) {
      flushParagraph();
      flushList();
      continue;
    }

    // 1. Markdown headings (#, ##, ###), optionally wrapping a bracketed label
    const headingMatch = HEADING_PATTERN.exec(trimmed);
    if (headingMatch) {
      const level = Math.min(3, headingMatch[1].length) as 1 | 2 | 3;
      const headingBody = unwrapOuterBold(headingMatch[2]);
      const innerBracket = BRACKETED_SECTION_PATTERN.exec(headingBody);
      if (innerBracket) {
        pushHeading(level, innerBracket[1]);
        if (innerBracket[2] && innerBracket[2].trim()) {
          pushParagraphLine(innerBracket[2]);
        }
      } else {
        pushHeading(level, headingBody);
      }
      continue;
    }

    // 2. Bracketed section labels ([EXECUTIVE VERDICT], **[CASH FLOW ANALYSIS]**, **[KEY RISKS]:**, [MOVE-IN CAPITAL DRAIN]: ...)
    const candidateForBracket = unwrapOuterBold(trimmed);
    const bracketMatch = BRACKETED_SECTION_PATTERN.exec(candidateForBracket);
    if (bracketMatch) {
      pushHeading(3, bracketMatch[1]);
      if (bracketMatch[2] && bracketMatch[2].trim()) {
        const trailing = bracketMatch[2].trim();
        const trailingBullet = BULLET_PATTERN.exec(trailing);
        if (trailingBullet) {
          currentList = { ordered: false, items: [parseInlineSegments(trailingBullet[1])] };
          lastHeadingKey = '';
        } else {
          pushParagraphLine(trailing);
        }
      }
      continue;
    }

    // 3. Unordered bullet list items
    const bulletMatch = BULLET_PATTERN.exec(trimmed);
    if (bulletMatch) {
      flushParagraph();
      lastHeadingKey = '';
      if (!currentList || currentList.ordered) {
        flushList();
        currentList = { ordered: false, items: [] };
      }
      currentList.items.push(parseInlineSegments(bulletMatch[1].trim()));
      continue;
    }

    // 4. Ordered list items
    const orderedMatch = ORDERED_PATTERN.exec(trimmed);
    if (orderedMatch) {
      flushParagraph();
      lastHeadingKey = '';
      if (!currentList || !currentList.ordered) {
        flushList();
        currentList = { ordered: true, items: [] };
      }
      currentList.items.push(parseInlineSegments(orderedMatch[1].trim()));
      continue;
    }

    // 5. Standalone bold line acting as a mini-heading when formatted like **Cash Flow Impact:**
    const unwrappedLine = unwrapOuterBold(trimmed);
    if (unwrappedLine !== trimmed && unwrappedLine.length <= 60 && !trimmed.slice(2, -2).includes('**')) {
      const withoutColon = unwrappedLine.endsWith(':') ? unwrappedLine.slice(0, -1).trim() : unwrappedLine;
      if (withoutColon.length > 0 && !/[.!?]$/.test(withoutColon)) {
        pushHeading(3, withoutColon);
        continue;
      }
    }

    // 6. Standard prose line
    pushParagraphLine(trimmed);
  }

  flushParagraph();
  flushList();

  return blocks;
}
