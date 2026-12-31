
import { render, screen, fireEvent } from '@testing-library/react';
import { vi } from 'vitest';

vi.mock('@zxing/browser', () => {
  class BrowserCodeReader {
    static listVideoInputDevices = vi.fn().mockResolvedValue([
      { deviceId: 'cam-1', label: 'Test Camera' },
    ]);
  }

  class BrowserMultiFormatReader {
    decodeFromVideoDevice = vi.fn().mockResolvedValue(undefined);
    reset = vi.fn();
  }

  return { BrowserCodeReader, BrowserMultiFormatReader };
});

import BarcodeScanner from '../components/BarcodeScanner';

describe('BarcodeScanner component', () => {
  it('renders the scanner modal', async () => {
    const onScan = vi.fn();
    const onClose = vi.fn();

    render(<BarcodeScanner onScan={onScan} onClose={onClose} />);

    expect(screen.getByText('Scan Barcode')).toBeInTheDocument();
    expect(screen.getByText('Cancel')).toBeInTheDocument();

    expect(
      await screen.findByText('Point camera at barcode...')
    ).toBeInTheDocument();
  });

  it('calls onClose when Cancel is clicked', async () => {
    const onScan = vi.fn();
    const onClose = vi.fn();

    render(<BarcodeScanner onScan={onScan} onClose={onClose} />);

    await screen.findByText('Point camera at barcode...');
    fireEvent.click(screen.getByText('Cancel'));

    expect(onClose).toHaveBeenCalledOnce();
  });

  it('calls onClose when × button is clicked', async () => {
    const onScan = vi.fn();
    const onClose = vi.fn();

    render(<BarcodeScanner onScan={onScan} onClose={onClose} />);

    await screen.findByText('Point camera at barcode...');
    fireEvent.click(screen.getByText('×'));

    expect(onClose).toHaveBeenCalledOnce();
  });
});
