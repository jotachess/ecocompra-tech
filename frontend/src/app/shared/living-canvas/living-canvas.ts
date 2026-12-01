import {
  AfterViewInit,
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  NgZone,
  OnDestroy,
  ViewChild,
  inject,
} from '@angular/core';

interface EcoDot {
  x: number;
  y: number;
  vx: number;
  vy: number;
  r: number;
  teal: boolean;
}

@Component({
  selector: 'app-living-canvas',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<canvas #canvas class="living-canvas" aria-hidden="true"></canvas>`,
  styles: `
    :host {
      position: fixed;
      inset: 0;
      z-index: 0;
      pointer-events: none;
      display: block;
    }

    .living-canvas {
      display: block;
      width: 100%;
      height: 100%;
    }
  `,
})
export class LivingCanvas implements AfterViewInit, OnDestroy {
  @ViewChild('canvas', { static: true })
  private canvasRef!: ElementRef<HTMLCanvasElement>;

  private zone = inject(NgZone);
  private ctx: CanvasRenderingContext2D | null = null;
  private rafId = 0;
  private width = 0;
  private height = 0;
  private reducedMotion = false;
  private dots: EcoDot[] = [];
  private mouse = { active: false, tx: 0.5, ty: 0.4, x: 0.5, y: 0.4 };
  private motionMedia?: MediaQueryList;

  private readonly onMove = (e: PointerEvent) => {
    if (!this.width || !this.height) return;
    this.mouse.active = true;
    this.mouse.tx = e.clientX / this.width;
    this.mouse.ty = e.clientY / this.height;
  };

  private readonly onLeave = () => {
    this.mouse.active = false;
  };

  private readonly onResize = () => {
    this.resize();
    if (this.reducedMotion) this.drawFrame();
  };

  private readonly onVisibility = () => {
    if (!document.hidden && !this.reducedMotion && !this.rafId) this.start();
  };

  ngAfterViewInit(): void {
    this.ctx = this.canvasRef.nativeElement.getContext('2d');
    if (!this.ctx) return;

    this.motionMedia = window.matchMedia('(prefers-reduced-motion: reduce)');
    this.reducedMotion = this.motionMedia.matches;

    this.zone.runOutsideAngular(() => {
      this.resize();
      this.dots = Array.from({ length: 26 }, (_, i) => ({
        x: Math.random() * this.width,
        y: Math.random() * this.height,
        vx: (Math.random() - 0.5) * 0.45,
        vy: (Math.random() - 0.5) * 0.45,
        r: 2.5 + (i % 3),
        teal: i % 3 === 0,
      }));

      window.addEventListener('pointermove', this.onMove, { passive: true });
      window.addEventListener('pointerleave', this.onLeave, { passive: true });
      window.addEventListener('resize', this.onResize, { passive: true });
      document.addEventListener('visibilitychange', this.onVisibility);

      if (this.reducedMotion) this.drawFrame();
      else this.start();
    });
  }

  ngOnDestroy(): void {
    if (this.rafId) window.cancelAnimationFrame(this.rafId);
    window.removeEventListener('pointermove', this.onMove);
    window.removeEventListener('pointerleave', this.onLeave);
    window.removeEventListener('resize', this.onResize);
    document.removeEventListener('visibilitychange', this.onVisibility);
  }

  private resize(): void {
    const canvas = this.canvasRef.nativeElement;
    const dpr = Math.min(window.devicePixelRatio || 1, 2);
    this.width = window.innerWidth;
    this.height = window.innerHeight;
    canvas.width = Math.max(1, Math.floor(this.width * dpr));
    canvas.height = Math.max(1, Math.floor(this.height * dpr));
    this.ctx?.setTransform(dpr, 0, 0, dpr, 0, 0);
  }

  private start(): void {
    const loop = () => {
      if (document.hidden || this.reducedMotion) {
        this.rafId = 0;
        return;
      }
      this.drawFrame();
      this.rafId = window.requestAnimationFrame(loop);
    };
    this.rafId = window.requestAnimationFrame(loop);
  }

  private drawFrame(): void {
    const ctx = this.ctx;
    if (!ctx || !this.width || !this.height) return;

    this.mouse.x += (this.mouse.tx - this.mouse.x) * 0.08;
    this.mouse.y += (this.mouse.ty - this.mouse.y) * 0.08;
    const mx = this.mouse.x * this.width;
    const my = this.mouse.y * this.height;

    ctx.clearRect(0, 0, this.width, this.height);

    // Suave resplandor menta siguiendo el cursor
    const glow = ctx.createRadialGradient(mx, my, 0, mx, my, 240);
    glow.addColorStop(0, 'rgba(45, 138, 97, 0.09)');
    glow.addColorStop(1, 'rgba(244, 248, 245, 0)');
    ctx.fillStyle = glow;
    ctx.beginPath();
    ctx.arc(mx, my, 240, 0, Math.PI * 2);
    ctx.fill();

    const interactDist = 150;
    const linkDist = 125;

    for (const d of this.dots) {
      if (!this.reducedMotion) {
        d.x += d.vx;
        d.y += d.vy;

        if (this.mouse.active) {
          const dx = d.x - mx;
          const dy = d.y - my;
          const dist = Math.hypot(dx, dy);
          if (dist > 1 && dist < interactDist) {
            const push = (1 - dist / interactDist) * 0.9;
            d.x += (dx / dist) * push;
            d.y += (dy / dist) * push;
          }
        }

        if (d.x < 0 || d.x > this.width) d.vx *= -1;
        if (d.y < 0 || d.y > this.height) d.vy *= -1;
        d.x = Math.max(0, Math.min(this.width, d.x));
        d.y = Math.max(0, Math.min(this.height, d.y));
      }
    }

    ctx.lineWidth = 1;
    for (let i = 0; i < this.dots.length; i++) {
      const a = this.dots[i];

      if (this.mouse.active) {
        const distM = Math.hypot(a.x - mx, a.y - my);
        if (distM < interactDist) {
          const alpha = (1 - distM / interactDist) * 0.16;
          ctx.strokeStyle = `rgba(27, 94, 67, ${alpha.toFixed(3)})`;
          ctx.beginPath();
          ctx.moveTo(a.x, a.y);
          ctx.lineTo(mx, my);
          ctx.stroke();
        }
      }

      for (let j = i + 1; j < this.dots.length; j++) {
        const b = this.dots[j];
        const dist = Math.hypot(a.x - b.x, a.y - b.y);
        if (dist < linkDist) {
          const alpha = (1 - dist / linkDist) * 0.14;
          ctx.strokeStyle = `rgba(27, 94, 67, ${alpha.toFixed(3)})`;
          ctx.beginPath();
          ctx.moveTo(a.x, a.y);
          ctx.lineTo(b.x, b.y);
          ctx.stroke();
        }
      }
    }

    for (const d of this.dots) {
      ctx.fillStyle = d.teal ? 'rgba(39, 126, 124, 0.35)' : 'rgba(45, 138, 97, 0.38)';
      ctx.beginPath();
      ctx.arc(d.x, d.y, d.r, 0, Math.PI * 2);
      ctx.fill();
    }
  }
}
