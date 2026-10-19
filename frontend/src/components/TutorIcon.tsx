const ROBOT_EMBLEM = '/Cheerful_AI_Tutor_Robot_Emblem-removebg-preview.png';

export function TutorIcon({ className = 'h-8 w-8' }: { className?: string }) {
  return <img src={ROBOT_EMBLEM} alt="" aria-hidden="true" className={`shrink-0 object-contain ${className}`} />;
}
