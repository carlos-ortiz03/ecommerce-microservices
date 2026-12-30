"use client";

// Replaces the whole page when the layout itself fails, so it can't use the shop's components or styles
export default function GlobalError() {
  return (
    <html lang="en">
      <body style={{ fontFamily: "system-ui, sans-serif", padding: "3rem 1.25rem", textAlign: "center" }}>
        <title>Something went wrong | Shirt Shop</title>
        <h1>Something went wrong</h1>
        <p>
          <a href="/">Go back to the shop</a>
        </p>
      </body>
    </html>
  );
}
