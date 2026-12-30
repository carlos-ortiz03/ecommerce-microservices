export type ShirtLook = {
  color: string;
  neck: "crew" | "v" | "polo" | "shirt";
  longSleeves: boolean;
  pocket: boolean;
  pattern: "plain" | "stripes" | "check";
};

const COLORS: Record<string, string> = {
  white: "#f8f8f6",
  black: "#2b2b2e",
  navy: "#26365a",
  olive: "#6d7047",
  grey: "#9b9da1",
  gray: "#9b9da1",
  blue: "#7ea3cc",
  green: "#3f7358",
  sand: "#d9c7a3",
  red: "#a8403a",
  indigo: "#46597f",
};

// Shown until a shirt has a photo. The drawing follows the name, like "Oxford Button-Down, Blue"
export function shirtLook(name: string): ShirtLook {
  const words: string[] = name.toLowerCase().match(/[a-z]+/g) ?? [];
  const has = (...options: string[]) => options.some((option) => words.includes(option));
  const color = words.findLast((word) => Object.hasOwn(COLORS, word));
  const neck = has("polo") ? "polo" : has("shirt", "button", "oxford") ? "shirt" : /v-?neck/i.test(name) ? "v" : "crew";
  return {
    color: color ? COLORS[color] : "#b9b4ab",
    neck,
    longSleeves: neck === "shirt" || has("long"),
    pocket: neck === "shirt" || has("pocket"),
    pattern: has("striped", "stripe", "stripes") ? "stripes" : has("check", "checked", "flannel") ? "check" : "plain",
  };
}
