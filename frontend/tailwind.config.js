/** @type {import('tailwindcss').Config} */
module.exports = {
  content: ["./src/**/*.{html,ts}"],
  theme: {
    extend: {
      colors: {
        pitch: {
          DEFAULT: "#0B7A3B",
          50: "#E8F5EC",
          100: "#D1EBDA",
          600: "#0B7A3B",
          700: "#09622F",
        },
        night: {
          DEFAULT: "#0F2A1A",
          800: "#15331F",
          900: "#0F2A1A",
        },
        amber: {
          DEFAULT: "#F59E0B",
          50: "#FEF3E2",
          100: "#FDE7C5",
          600: "#F59E0B",
          700: "#8A5200",
        },
        mist: {
          DEFAULT: "#F2F7F3",
        },
      },
      fontFamily: {
        display: ["'Barlow Condensed'", "sans-serif"],
        sans: ["'DM Sans'", "sans-serif"],
      },
      borderColor: {
        DEFAULT: "rgba(15, 42, 26, 0.12)",
      },
      borderRadius: {
        xl: "12px",
        "2xl": "16px",
      },
      boxShadow: {
        card: "0 1px 2px rgba(15, 42, 26, 0.06), 0 1px 1px rgba(15, 42, 26, 0.04)",
      },
    },
  },
  plugins: [],
};
