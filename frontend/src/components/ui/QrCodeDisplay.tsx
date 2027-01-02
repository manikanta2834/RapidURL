import { QRCodeSVG } from 'qrcode.react';

interface QrCodeDisplayProps {
  value: string;
  size?: number;
  bgColor?: string;
  fgColor?: string;
}

export default function QrCodeDisplay({
  value,
  size = 112,
  bgColor = '#FFFFFF',
  fgColor = '#14201E',
}: QrCodeDisplayProps) {
  return (
    <QRCodeSVG
      value={value}
      size={size}
      marginSize={4}
      level="M"
      bgColor={bgColor}
      fgColor={fgColor}
    />
  );
}
