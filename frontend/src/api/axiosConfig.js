import axios from 'axios';

const api = axios.create({
    baseURL: process.env.REACT_APP_API_URL || 'http://localhost:8080',
    headers: {
        'Content-Type': 'application/json',
    },
});

// Only these exact routes are truly public: nobody is logged in yet when they
// run, so a stale or missing token must never block them.
// Registering a NEW passkey (register/start, register/finish) requires the
// user to already be logged in with their password, so the token must be
// attached there, same as any other page in the app.
const PUBLIC_AUTH_PATHS = [
    '/auth/login',
    '/auth/signup',
    '/auth/passkey/login/start',
    '/auth/passkey/login/finish',
];

const isPublicAuthUrl = (url) => PUBLIC_AUTH_PATHS.some((path) => url?.startsWith(path));

api.interceptors.request.use(
    (config) => {
        const token = localStorage.getItem('token');
        if (token && !isPublicAuthUrl(config.url)) {
            config.headers.Authorization = `Bearer ${token}`;
        }
        return config;
    },
    (error) => Promise.reject(error)
);

api.interceptors.response.use(
    (response) => response,
    (error) => {
        if (error.response?.status === 401 && !isPublicAuthUrl(error.config?.url)) {
            localStorage.removeItem('token');
            window.location.href = '/login';
        }
        return Promise.reject(error);
    }
);

export default api;
