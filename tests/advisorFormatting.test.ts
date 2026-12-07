import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { parseAdvisorResponse, parseInlineSegments } from '../src/utils/advisorTextParser.ts';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const rootDir = path.resolve(__dirname, '..');

describe('AI Financial Advisor Response Formatting Suite', () => {
  it('parses **bold** spans cleanly while preserving currency values, percentages, and dangling markers', () => {
    const segments = parseInlineSegments(
      'Rent is **₹22,000/mo** (**22.0%** of net income) leaving ₹48,000 free. Dangling ** remains plain.'
    );

    assert.deepEqual(segments, [
      { type: 'text', text: 'Rent is ' },
      { type: 'bold', text: '₹22,000/mo' },
      { type: 'text', text: ' (' },
      { type: 'bold', text: '22.0%' },
      { type: 'text', text: ' of net income) leaving ₹48,000 free. Dangling ** remains plain.' },
    ]);
  });

  it('parses Markdown headings (#, ##, ###) and strips redundant bold wrappers', () => {
    const blocks = parseAdvisorResponse(
      '# Lease Assessment\n\n## **Monthly Affordability**\n\n### Stress Test Note\nBuffer remains positive.'
    );

    assert.equal(blocks.length, 4);
    assert.equal(blocks[0].type, 'heading');
    if (blocks[0].type === 'heading') {
      assert.equal(blocks[0].level, 1);
      assert.equal(blocks[0].text, 'Lease Assessment');
    }
    assert.equal(blocks[1].type, 'heading');
    if (blocks[1].type === 'heading') {
      assert.equal(blocks[1].level, 2);
      assert.equal(blocks[1].text, 'Monthly Affordability');
    }
    assert.equal(blocks[2].type, 'heading');
    if (blocks[2].type === 'heading') {
      assert.equal(blocks[2].level, 3);
      assert.equal(blocks[2].text, 'Stress Test Note');
    }
    assert.equal(blocks[3].type, 'paragraph');
  });

  it('parses unordered bullets (-, *, •) and ordered lists with inline bold formatting', () => {
    const blocks = parseAdvisorResponse(
      [
        '- **Rent Ratio:** 22.0% of net monthly income',
        '* **Move-In Drain:** ₹72,500 upfront (18.1% of savings)',
        '• Emergency runway exceeds **6 months**',
        '',
        '1. Request **5% escalation cap**',
        '2. Confirm society maintenance terms',
      ].join('\n')
    );

    assert.equal(blocks.length, 2);
    assert.equal(blocks[0].type, 'list');
    if (blocks[0].type === 'list') {
      assert.equal(blocks[0].ordered, false);
      assert.equal(blocks[0].items.length, 3);
      assert.deepEqual(blocks[0].items[0], [
        { type: 'bold', text: 'Rent Ratio:' },
        { type: 'text', text: ' 22.0% of net monthly income' },
      ]);
      assert.equal(blocks[0].items[2][1].text, '6 months');
    }

    assert.equal(blocks[1].type, 'list');
    if (blocks[1].type === 'list') {
      assert.equal(blocks[1].ordered, true);
      assert.equal(blocks[1].items.length, 2);
      assert.deepEqual(blocks[1].items[0], [
        { type: 'text', text: 'Request ' },
        { type: 'bold', text: '5% escalation cap' },
      ]);
    }
  });

  it('renders paragraphs and preserves soft line breaks, Unicode, and percentages', () => {
    const blocks = parseAdvisorResponse(
      'First line — ₹1,00,000 net pay.\nSecond line — 30% benchmark.\n\nSecond paragraph remains separate.'
    );

    assert.equal(blocks.length, 2);
    assert.equal(blocks[0].type, 'paragraph');
    if (blocks[0].type === 'paragraph') {
      assert.equal(blocks[0].lines.length, 2);
      assert.equal(blocks[0].lines[0][0].text, 'First line — ₹1,00,000 net pay.');
      assert.equal(blocks[0].lines[1][0].text, 'Second line — 30% benchmark.');
    }
    assert.equal(blocks[1].type, 'paragraph');
    if (blocks[1].type === 'paragraph') {
      assert.equal(blocks[1].lines[0][0].text, 'Second paragraph remains separate.');
    }
  });

  it('cleans bracketed section labels without raw [ ] or ** artifacts and avoids adjacent duplicates', () => {
    const blocks = parseAdvisorResponse(
      [
        '**[EXECUTIVE VERDICT]**',
        '### [EXECUTIVE VERDICT]',
        'Comfortable rental fit at **22.0%** rent-to-income ratio.',
        '',
        '**[KEY RISKS]:**',
        '- Utility inflation (+20%)',
        '',
        '[MOVE-IN CAPITAL DRAIN]: Upfront cost is ₹72,500.',
      ].join('\n')
    );

    assert.equal(blocks.length, 6);

    assert.equal(blocks[0].type, 'heading');
    if (blocks[0].type === 'heading') {
      assert.equal(blocks[0].text, 'Executive Verdict');
    }

    assert.equal(blocks[1].type, 'paragraph');
    assert.equal(blocks[2].type, 'heading');
    if (blocks[2].type === 'heading') {
      assert.equal(blocks[2].text, 'Key Risks');
    }
    assert.equal(blocks[3].type, 'list');

    assert.equal(blocks[4].type, 'heading');
    if (blocks[4].type === 'heading') {
      assert.equal(blocks[4].text, 'Move-In Capital Drain');
    }
    assert.equal(blocks[5].type, 'paragraph');
    if (blocks[5].type === 'paragraph') {
      assert.equal(blocks[5].lines[0][0].text, 'Upfront cost is ₹72,500.');
    }
  });

  it('preserves plain-text rule-based fallback summaries and handles empty/XSS inputs safely', () => {
    const fallbackText =
      'Comprehensive lease evaluation for 1.5 BHK HSR Layout Startup Hub in HSR Layout. Base monthly rent of ₹22000.00 represents 22.0% of net take-home earnings (₹100000.00).';
    const blocks = parseAdvisorResponse(fallbackText);

    assert.equal(blocks.length, 1);
    assert.equal(blocks[0].type, 'paragraph');
    if (blocks[0].type === 'paragraph') {
      assert.equal(blocks[0].lines[0][0].text, fallbackText);
    }

    assert.deepEqual(parseAdvisorResponse(''), []);
    assert.deepEqual(parseAdvisorResponse(null), []);

    const xssPayload = '<script>alert("xss")</script> **bold**';
    const xssSegments = parseInlineSegments(xssPayload);
    assert.equal(xssSegments[0].text, '<script>alert("xss")</script> ');
    assert.deepEqual(xssSegments[1], { type: 'bold', text: 'bold' });
  });

  it('wires AdvisorFormattedText into diagnosis and Q&A panels without dangerouslySetInnerHTML or duplicate prompt tags', () => {
    const formatterComponent = fs.readFileSync(
      path.join(rootDir, 'src', 'components', 'finance', 'AdvisorFormattedText.tsx'),
      'utf-8'
    );
    const panelComponent = fs.readFileSync(
      path.join(rootDir, 'src', 'components', 'finance', 'AiFinancialAdvisorPanel.tsx'),
      'utf-8'
    );
    const qnaComponent = fs.readFileSync(
      path.join(rootDir, 'src', 'components', 'finance', 'AiAdvisorQna.tsx'),
      'utf-8'
    );
    const advisorService = fs.readFileSync(
      path.join(rootDir, 'backend', 'src', 'main', 'java', 'com', 'rentfair', 'service', 'AiFinancialAdvisorService.java'),
      'utf-8'
    );

    assert.equal(formatterComponent.includes('dangerouslySetInnerHTML'), false);
    assert.equal(panelComponent.includes('dangerouslySetInnerHTML'), false);
    assert.equal(qnaComponent.includes('dangerouslySetInnerHTML'), false);

    assert.match(panelComponent, /<AdvisorFormattedText\s+content=\{diagnosis\.diagnosisSummary\}\s*\/>/);
    assert.match(qnaComponent, /<AdvisorFormattedText\s+content=\{entry\.response\.answer\}\s+compact\s*\/>/);
    assert.equal(advisorService.includes('[CASH FLOW ANALYSIS]'), false);
    assert.equal(advisorService.includes('[RECOMMENDED ACTION PLAN]'), false);
  });
});
