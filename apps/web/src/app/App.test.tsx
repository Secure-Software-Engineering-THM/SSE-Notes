import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import App from "./App.tsx";

describe("App", () => {
  it("renders the heading and increments the counter", () => {
    render(<App />);

    expect(screen.getByRole("heading", { level: 1, name: "Get started" })).toBeInTheDocument();

    const counterButton = screen.getByRole("button", { name: "Count is 0" });
    expect(counterButton).toBeInTheDocument();

    fireEvent.click(counterButton);

    expect(screen.getByRole("button", { name: "Count is 1" })).toBeInTheDocument();
  });
});
