const express = require('express');
const mongoose = require('mongoose');
const cors = require('cors');
require('dotenv').config();

const donationsRouter = require('./routes/donations');

const app = express();
app.use(cors());
app.use(express.json({ limit: '8mb' }));

app.get('/health', (_req, res) => {
  res.json({ ok: true, service: 'share-food-share-love-api' });
});

app.use('/api/donations', donationsRouter);

app.use((err, _req, res, _next) => {
  const status = err.name === 'ValidationError' || err.name === 'CastError' ? 400 : 500;
  res.status(status).json({
    error: err.message || 'Internal server error',
  });
});

const PORT = process.env.PORT || 4000;
const MONGO_URI = process.env.MONGODB_URI;

async function startServer() {
  if (!MONGO_URI) {
    throw new Error('MONGODB_URI environment variable is required');
  }
  await mongoose.connect(MONGO_URI);
  console.log('Connected to MongoDB Atlas');
  app.listen(PORT, () => {
    console.log(`Share Food Share Love API listening on port ${PORT}`);
  });
}

if (require.main === module) {
  startServer().catch((err) => {
    console.error('Failed to start server:', err);
    process.exit(1);
  });
}

module.exports = app;
