import React, { useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import Logo from '../components/Logo';
import Reveal from '../components/Reveal';
import { SplitTitle, Cursor, Magnetic } from '../components/fx/Fx';
import { PrefToggles } from '../components/fx/Prefs';
import './LandingPage.css';
import './LandingCinematic.css';

const SCENES = [
  { align: 'center', tag: 'Clearside Pay', title: 'Financial clarity, engineered.',
    text: 'Built for South African businesses, from the spaza shop on the corner to the growing retailer.' },
  { align: 'left', tag: 'The problem', title: 'Running a business is hard enough.',
    text: 'Receipts, cash, card slips and stock everywhere, and no clear picture of where the money went.' },
  { align: 'left', tag: 'The answer', title: "Understanding your money shouldn't be.",
    points: ['Live cash position and margins', 'Expense breakdowns and reports', 'Ask about your numbers in plain language'] },
  { align: 'left', tag: 'Coming soon', title: 'Card payments, live.',
    text: 'Tap, chip, swipe, Apple Pay, Google Pay and QR. Every payment lands on your dashboard the moment it clears.' },
  { align: 'left', tag: 'Coming soon', title: 'Stock, scanned.',
    text: 'Scan barcodes or QR codes to track stock in and out, with low-stock alerts and supplier tracking.' },
  { align: 'center', tag: 'Get started', title: 'See your business clearly.', cta: true },
];

const CARDS = [
  ['01 // CASH FLOW', 'Know your cash position', 'See your opening balance, money in, money out and what is left, for any month, without spreadsheets.'],
  ['02 // MARGINS', 'See what you really keep', 'Fixed and variable costs are separated automatically, so you can see your gross and net profit margins at a glance.'],
  ['03 // INSIGHTS', 'Ask about your numbers', 'Ask questions in plain language, like "where am I spending the most?", and get clear answers and forecasts.'],
];

const SPECS = [
  ['R0,01', 'Accurate to the cent'],
  ['30 days', 'Of Pro free, no card needed'],
  ['1', 'Owner per business, nobody else sees your data'],
  ['R0', 'Free plan, forever'],
];

/**
 * One full-screen scene. Fades and slides in only while it is the one
 * closest to the centre of the viewport, using IntersectionObserver
 * (cheap, native, no scroll-tied JS math) instead of GSAP ScrollTrigger.
 */
const Scene = ({ scene, index, onEnter }) => {
  const ref = useRef(null);
  const [visible, setVisible] = useState(index === 0);

  useEffect(() => {
    const el = ref.current;
    if (!el) return undefined;
    const observer = new IntersectionObserver(
      ([entry]) => {
        setVisible(entry.isIntersecting);
        if (entry.isIntersecting) onEnter(index);
      },
      { threshold: 0.5 }
    );
    observer.observe(el);
    return () => observer.disconnect();
  }, [index, onEnter]);

  return (
    <div ref={ref} className={`cine-step ${scene.align} ${visible ? 'is-visible' : ''}`}>
      <div className="cine-copy">
        <span className="cine-tag">{scene.tag}</span>
        <SplitTitle text={scene.title} />
        {scene.text && <p>{scene.text}</p>}
        {scene.points && (
          <ul className="cine-points">
            {scene.points.map((pt) => <li key={pt}>{pt}</li>)}
          </ul>
        )}
        {scene.cta && (
          <div className="cine-cta">
            <Magnetic>
              <button className="landing-btn-gold landing-btn-lg" onClick={() => window.__cs_navigate_signup?.()}>
                Start 30 Days of Pro Free
              </button>
            </Magnetic>
            <button className="landing-btn-outline landing-btn-lg" onClick={() => window.__cs_navigate_pricing?.()}>
              See Pricing
            </button>
          </div>
        )}
      </div>
    </div>
  );
};

const LandingPage = () => {
  const navigate = useNavigate();
  const trackRef = useRef(null);
  const barRef = useRef(null);
  const [activeIndex, setActiveIndex] = useState(0);

  // Scenes render plain <button onClick> everywhere except the CTA scene's two
  // buttons, which live inside a memoised list item — exposing navigate via a
  // tiny global keeps that component free of a navigate prop just to satisfy two buttons.
  useEffect(() => {
    window.__cs_navigate_signup = () => navigate('/signup');
    window.__cs_navigate_pricing = () => navigate('/pricing');
    return () => {
      delete window.__cs_navigate_signup;
      delete window.__cs_navigate_pricing;
    };
  }, [navigate]);

  // A simple scroll-progress bar across the whole scene track, using a single
  // passive scroll listener rather than a smooth-scroll library.
  useEffect(() => {
    const track = trackRef.current;
    if (!track) return undefined;

    let ticking = false;
    const update = () => {
      ticking = false;
      const rect = track.getBoundingClientRect();
      const total = rect.height - window.innerHeight;
      const scrolled = Math.min(Math.max(-rect.top, 0), total);
      const progress = total > 0 ? scrolled / total : 0;
      if (barRef.current) barRef.current.style.transform = `scaleX(${progress})`;
    };

    const onScroll = () => {
      if (!ticking) {
        ticking = true;
        requestAnimationFrame(update);
      }
    };

    update();
    window.addEventListener('scroll', onScroll, { passive: true });
    return () => window.removeEventListener('scroll', onScroll);
  }, []);

  return (
    <div className="landing-container">
      <Cursor />

      <nav className="landing-nav cine-nav">
        <div onClick={() => navigate('/')} style={{ cursor: 'pointer' }}>
          <Logo />
        </div>
        <ul className="landing-nav-links">
          <li onClick={() => navigate('/about')}>About</li>
          <li onClick={() => navigate('/pricing')}>Pricing</li>
          <li onClick={() => navigate('/help')}>Help & FAQ</li>
          <li onClick={() => navigate('/contact')}>Contact</li>
        </ul>
        <div className="landing-nav-actions">
          <PrefToggles />
          <button className="landing-btn-outline" onClick={() => navigate('/login')}>Sign In</button>
          <Magnetic>
            <button className="landing-btn-gold" onClick={() => navigate('/signup')}>Get Started</button>
          </Magnetic>
        </div>
      </nav>

      <section ref={trackRef} className="cine-track static">
        {SCENES.map((s, i) => (
          <Scene key={s.title} scene={s} index={i} onEnter={setActiveIndex} />
        ))}
        <div className="cine-progress" ref={barRef} />
        {activeIndex < SCENES.length - 1 && <div className="cine-scroll-hint">Scroll</div>}
      </section>

      <div className="landing-after cs-studio">
        <section className="landing-specs-bar">
          {SPECS.map(([value, label]) => (
            <div className="landing-spec-item" key={label}><h4>{value}</h4><p>{label}</p></div>
          ))}
        </section>

        <section className="landing-showcase">
          <div className="landing-section-header">
            <span>Core Capabilities</span>
            <SplitTitle text="Everything your business needs to see." />
          </div>
          <div className="landing-grid-3">
            {CARDS.map(([num, title, text], i) => (
              <Reveal key={num} delay={i * 150} className="landing-showcase-card cs-metal">
                <div className="landing-card-number">{num}</div>
                <h3>{title}</h3>
                <p>{text}</p>
              </Reveal>
            ))}
          </div>
        </section>

        <footer className="landing-footer">
          <div>&copy; 2026 Clearside Pay. All rights reserved.</div>
          <div className="landing-footer-links">
            <span onClick={() => navigate('/about')}>About</span>
            <span onClick={() => navigate('/pricing')}>Pricing</span>
            <span onClick={() => navigate('/help')}>Help & FAQ</span>
            <span onClick={() => navigate('/contact')}>Contact</span>
            <span onClick={() => navigate('/privacy')}>Privacy</span>
            <span onClick={() => navigate('/terms')}>Terms</span>
            <a href="mailto:support.clearsidepay@gmail.com">support.clearsidepay@gmail.com</a>
          </div>
          <div>Johannesburg &bull; Gauteng &bull; South Africa</div>
        </footer>
      </div>
    </div>
  );
};

export default LandingPage;
