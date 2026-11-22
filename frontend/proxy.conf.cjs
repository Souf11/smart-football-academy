module.exports = {
  '/api/**': {
    target: process.env.SFA_API_PROXY_TARGET || 'http://localhost:8080',
    changeOrigin: true,
  },
};
