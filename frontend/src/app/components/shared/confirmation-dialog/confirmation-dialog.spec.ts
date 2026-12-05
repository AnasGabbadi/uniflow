import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ConfirmationDialog } from './confirmation-dialog';

describe('ConfirmationDialog', () => {
  let component: ConfirmationDialog;
  let fixture: ComponentFixture<ConfirmationDialog>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ConfirmationDialog],
    }).compileComponents();

    fixture = TestBed.createComponent(ConfirmationDialog);
    component = fixture.componentInstance;
    await fixture.whenStable();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });

  it("n'affiche rien tant que open vaut false", () => {
    fixture.detectChanges();

    expect((fixture.nativeElement as HTMLElement).querySelector('[role="alertdialog"]')).toBeNull();
  });

  it('affiche le titre et le message quand open vaut true', () => {
    fixture.componentRef.setInput('open', true);
    fixture.componentRef.setInput('title', 'Delete training');
    fixture.componentRef.setInput('message', 'Delete the training "DevOps"?');
    fixture.detectChanges();

    const dialogue = (fixture.nativeElement as HTMLElement).querySelector('[role="alertdialog"]');
    expect(dialogue?.getAttribute('aria-modal')).toBe('true');
    expect(dialogue?.querySelector('h2')?.textContent).toContain('Delete training');
    expect(dialogue?.textContent).toContain('Delete the training "DevOps"?');
  });

  it('émet confirmed sur « Confirm » et cancelled sur « Cancel »', () => {
    fixture.componentRef.setInput('open', true);
    fixture.detectChanges();
    const confirme = vi.fn();
    const annule = vi.fn();
    component.confirmed.subscribe(confirme);
    component.cancelled.subscribe(annule);
    const element = fixture.nativeElement as HTMLElement;

    (element.querySelector('button.confirm') as HTMLButtonElement).click();
    expect(confirme).toHaveBeenCalledTimes(1);
    expect(annule).not.toHaveBeenCalled();

    (element.querySelector('button.cancel') as HTMLButtonElement).click();
    expect(annule).toHaveBeenCalledTimes(1);
  });

  it('relie le titre et le message par aria-labelledby et aria-describedby', () => {
    fixture.componentRef.setInput('open', true);
    fixture.componentRef.setInput('title', 'Delete training');
    fixture.componentRef.setInput('message', 'Sure?');
    fixture.detectChanges();
    const dialogue = (fixture.nativeElement as HTMLElement).querySelector(
      '[role="alertdialog"]',
    ) as HTMLElement;

    const titre = dialogue.querySelector(`#${dialogue.getAttribute('aria-labelledby')}`);
    const message = dialogue.querySelector(`#${dialogue.getAttribute('aria-describedby')}`);
    expect(titre?.textContent).toContain('Delete training');
    expect(message?.textContent).toContain('Sure?');
  });

  it('affiche les libellés personnalisés des boutons', () => {
    fixture.componentRef.setInput('open', true);
    fixture.componentRef.setInput('cancelLabel', 'Keep enrollment');
    fixture.componentRef.setInput('confirmLabel', 'Cancel enrollment');
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;

    expect(element.querySelector('button.cancel')?.textContent).toContain('Keep enrollment');
    expect(element.querySelector('button.confirm')?.textContent).toContain('Cancel enrollment');
  });

  it("met le focus sur le premier bouton à l'ouverture", () => {
    fixture.componentRef.setInput('open', true);
    fixture.detectChanges();

    const premier = (fixture.nativeElement as HTMLElement).querySelector('button.cancel');
    expect(document.activeElement).toBe(premier);
  });

  it('rend le focus au bouton déclencheur à la fermeture', () => {
    const declencheur = document.createElement('button');
    document.body.appendChild(declencheur);
    declencheur.focus();

    fixture.componentRef.setInput('open', true);
    fixture.detectChanges();
    expect(document.activeElement).not.toBe(declencheur);

    fixture.componentRef.setInput('open', false);
    fixture.detectChanges();
    expect(document.activeElement).toBe(declencheur);
    declencheur.remove();
  });

  it('émet cancelled sur Échap seulement quand la boîte est ouverte', () => {
    const annule = vi.fn();
    component.cancelled.subscribe(annule);
    fixture.detectChanges();

    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
    expect(annule).not.toHaveBeenCalled();

    fixture.componentRef.setInput('open', true);
    fixture.detectChanges();
    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
    expect(annule).toHaveBeenCalledTimes(1);
  });
});
