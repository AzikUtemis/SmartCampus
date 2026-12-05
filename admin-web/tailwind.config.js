/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{js,ts,jsx,tsx}'],
  theme: {
    extend: {
      colors: {
        navy: {
          950: '#040A18',
          925: '#071228',
          900: '#0A1A3A',
          875: '#0E2248',
          850: '#132B59',
          800: '#1A386D',
          750: '#224580',
          700: '#2B5394',
          600: '#3D67A8',
          500: '#5A82C2',
          400: '#7EA3DC',
          200: '#B5CDF2',
        },
        gold: {
          100: '#FDF2D0',
          200: '#F7E2A0',
          300: '#EFCF6D',
          400: '#E5BC3B',
          500: '#D4AF37',
          600: '#B88E1F',
          700: '#8F6C12',
        },
      },
      fontFamily: {
        sans: ['Inter', 'system-ui', '-apple-system', 'Segoe UI', 'Roboto', 'sans-serif'],
      },
    },
  },
  plugins: [],
};
