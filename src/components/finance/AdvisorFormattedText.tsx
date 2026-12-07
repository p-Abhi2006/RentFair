import React from 'react';
import {
  parseAdvisorResponse,
  InlineTextSegment,
} from '../../utils/advisorTextParser';

interface AdvisorFormattedTextProps {
  content: string | null | undefined;
  compact?: boolean;
  className?: string;
}

function renderInlineSegments(segments: InlineTextSegment[], keyPrefix: string): React.ReactNode {
  return segments.map((segment, index) => {
    if (segment.type === 'bold') {
      return (
        <strong key={`${keyPrefix}-b-${index}`} className="font-semibold text-white">
          {segment.text}
        </strong>
      );
    }
    return <React.Fragment key={`${keyPrefix}-t-${index}`}>{segment.text}</React.Fragment>;
  });
}

/**
 * Dependency-free, XSS-safe formatter for AI Financial Advisor and Q&A prose.
 * Renders headings, **bold** emphasis, bullet/ordered lists, paragraphs, and cleaned
 * bracketed section labels strictly via React text nodes (no raw HTML injection).
 */
export const AdvisorFormattedText: React.FC<AdvisorFormattedTextProps> = ({
  content,
  compact = false,
  className = '',
}) => {
  const blocks = parseAdvisorResponse(content);
  if (blocks.length === 0) {
    return null;
  }

  const baseTextClass = compact ? 'text-xs' : 'text-sm';

  return (
    <div className={`space-y-2.5 leading-relaxed font-sans text-slate-200 ${baseTextClass} ${className}`}>
      {blocks.map((block, blockIdx) => {
        if (block.type === 'heading') {
          if (block.level === 1) {
            return (
              <h3
                key={`blk-${blockIdx}`}
                className="text-sm font-mono font-bold text-white tracking-wide pt-1 first:pt-0"
              >
                {renderInlineSegments(block.segments, `h1-${blockIdx}`)}
              </h3>
            );
          }
          if (block.level === 2) {
            return (
              <h4
                key={`blk-${blockIdx}`}
                className="text-xs font-mono font-bold uppercase tracking-wider text-rf-teal pt-1 first:pt-0"
              >
                {renderInlineSegments(block.segments, `h2-${blockIdx}`)}
              </h4>
            );
          }
          return (
            <h4
              key={`blk-${blockIdx}`}
              className="text-xs font-mono font-semibold uppercase tracking-wider text-cyan-300 pt-1 first:pt-0"
            >
              {renderInlineSegments(block.segments, `h3-${blockIdx}`)}
            </h4>
          );
        }

        if (block.type === 'list') {
          const ListTag = block.ordered ? 'ol' : 'ul';
          const listStyle = block.ordered
            ? 'list-decimal pl-5 space-y-1.5 text-slate-200'
            : 'list-disc pl-5 space-y-1.5 text-slate-200';
          return (
            <ListTag key={`blk-${blockIdx}`} className={listStyle}>
              {block.items.map((itemSegments, itemIdx) => (
                <li key={`blk-${blockIdx}-li-${itemIdx}`} className="leading-relaxed">
                  {renderInlineSegments(itemSegments, `li-${blockIdx}-${itemIdx}`)}
                </li>
              ))}
            </ListTag>
          );
        }

        return (
          <p key={`blk-${blockIdx}`} className="leading-relaxed">
            {block.lines.map((lineSegments, lineIdx) => (
              <React.Fragment key={`blk-${blockIdx}-ln-${lineIdx}`}>
                {lineIdx > 0 && <br />}
                {renderInlineSegments(lineSegments, `p-${blockIdx}-${lineIdx}`)}
              </React.Fragment>
            ))}
          </p>
        );
      })}
    </div>
  );
};
