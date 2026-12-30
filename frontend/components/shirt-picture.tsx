import { shirtLook } from "@/lib/shirt-look";

const LINE = "#00000040";
const ROWS = [78, 92, 106, 120, 134, 148, 162];
const COLUMNS = [62, 81, 119, 138];

// Also drawn into the link preview images, whose renderer knows no CSS classes: style it with attributes only
export function ShirtPicture({ name, size, className }: { name: string; size?: number; className?: string }) {
  const { color, neck, longSleeves, pocket, pattern } = shirtLook(name);
  const left = longSleeves ? "L38 48 L18 156 L40 161 L54 96" : "L38 48 L14 86 L39 102 L54 88";
  const right = longSleeves ? "L146 96 L160 161 L182 156 L162 48" : "L146 88 L161 102 L186 86 L162 48";
  const neckline = neck === "crew" ? "Q100 60 72 34" : neck === "v" ? "L100 70 L72 34" : "Q100 46 72 34";
  return (
    <svg viewBox="0 0 200 200" width={size} height={size} className={className} aria-hidden="true">
      <path
        d={`M72 34 ${left} L54 174 L146 174 ${right} L128 34 ${neckline} Z`}
        fill={color}
        stroke={LINE}
        strokeWidth="2"
        strokeLinejoin="round"
      />
      {pattern !== "plain" &&
        ROWS.map((y) => (
          <path key={y} d={`M55 ${y} L145 ${y}`} stroke="#ffffff" strokeOpacity={pattern === "check" ? "0.3" : "0.65"} strokeWidth="4" />
        ))}
      {pattern === "check" &&
        COLUMNS.map((x) => <path key={x} d={`M${x} 72 L${x} 173`} stroke="#00000040" strokeWidth="5" />)}
      {(neck === "polo" || neck === "shirt") && (
        <>
          <path d={neck === "polo" ? "M100 46 L100 88" : "M100 46 L100 173"} stroke={LINE} strokeWidth="2" />
          <path
            d="M72 34 L82 62 L100 44 L118 62 L128 34 Q100 48 72 34 Z"
            fill={color}
            stroke={LINE}
            strokeWidth="2"
            strokeLinejoin="round"
          />
          {(neck === "polo" ? [66, 80] : [66, 88, 110, 132, 154]).map((y) => (
            <circle key={y} cx="104" cy={y} r="2" fill="#ffffff" stroke="#00000066" strokeWidth="1" />
          ))}
        </>
      )}
      {pocket && <path d="M115 82 L137 82 L137 102 L126 108 L115 102 Z" fill={color} stroke={LINE} strokeWidth="2" />}
    </svg>
  );
}
