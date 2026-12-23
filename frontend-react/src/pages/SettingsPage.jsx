import { useState } from 'react';
import { Save } from 'lucide-react';
import { Button } from '../components/ui/Button';
import { Badge, Card } from '../components/ui/Card';
import { Input } from '../components/ui/Input';
import { PageTransition } from '../components/ui/MotionPrimitives';
import { ThemeToggle } from '../components/ui/ThemeToggle';
import { useAuth } from '../context/AuthContext';
import { useTheme } from '../context/ThemeContext';
import { useToast } from '../context/ToastContext';

export function SettingsPage() {
  const { user, profile, updateProfile } = useAuth();
  const { theme } = useTheme();
  const toast = useToast();

  const [fullName, setFullName] = useState(user?.fullName || '');
  const [headline, setHeadline] = useState(profile?.headline || '');
  const [location, setLocation] = useState(profile?.location || '');
  const [educationLevel, setEducationLevel] = useState(profile?.educationLevel || '');
  const [institution, setInstitution] = useState(profile?.institution || '');
  const [skillsText, setSkillsText] = useState((profile?.skills || []).join(', '));
  const [targetRolesText, setTargetRolesText] = useState((profile?.targetRoles || []).join(', '));
  const [experienceLevel, setExperienceLevel] = useState(profile?.experienceLevel || '');
  const [careerGoals, setCareerGoals] = useState(profile?.careerGoals || '');
  const [weeklyStudyHours, setWeeklyStudyHours] = useState(
    profile?.weeklyStudyHours ? String(profile.weeklyStudyHours) : ''
  );
  const [saving, setSaving] = useState(false);

  const handleSave = async (e) => {
    e.preventDefault();
    setSaving(true);
    try {
      await updateProfile({
        fullName: fullName.trim() || undefined,
        headline: headline.trim() || null,
        location: location.trim() || null,
        educationLevel: educationLevel.trim() || null,
        institution: institution.trim() || null,
        skills: skillsText
          .split(',')
          .map((s) => s.trim())
          .filter(Boolean),
        targetRoles: targetRolesText
          .split(',')
          .map((s) => s.trim())
          .filter(Boolean),
        experienceLevel: experienceLevel.trim() || null,
        careerGoals: careerGoals.trim() || null,
        weeklyStudyHours: weeklyStudyHours ? Number(weeklyStudyHours) : null,
        onboardingCompleted: true,
      });
      toast.success('Profile updated', 'Your CareerPilot profile changes have been saved.');
    } catch (err) {
      toast.error('Update failed', err?.message || 'Could not update profile.');
    } finally {
      setSaving(false);
    }
  };

  return (
    <PageTransition>
      <div style={{ display: 'flex', flexDirection: 'column', gap: '1.25rem', minWidth: 0 }}>
        <Card variant="sage">
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '1rem' }}>
            <div style={{ minWidth: 0 }}>
              <Badge tone="sage">Account & Preferences</Badge>
              <h1 style={{ fontSize: 'clamp(1.45rem, 2.5vw, 1.8rem)', marginTop: '0.55rem' }}>Profile & Settings</h1>
              <p style={{ marginTop: '0.3rem', overflowWrap: 'anywhere' }}>
                Signed in as <strong>{user?.email}</strong>
              </p>
            </div>
            <div style={{ display: 'flex', alignItems: 'center', flexWrap: 'wrap', gap: '0.6rem' }}>
              <span style={{ fontSize: '0.9rem', fontWeight: 600 }}>
                Theme: {theme === 'dark' ? 'Warm Dark' : 'Warm Light'}
              </span>
              <ThemeToggle />
            </div>
          </div>
        </Card>

        <Card variant="elevated">
          <form onSubmit={handleSave} style={{ display: 'flex', flexDirection: 'column', gap: '1rem' }}>
            <div className="cp-onboard-grid">
              <Input label="Full Name" value={fullName} onChange={(e) => setFullName(e.target.value)} />
              <Input label="Career Headline" value={headline} onChange={(e) => setHeadline(e.target.value)} />
              <Input label="Location" value={location} onChange={(e) => setLocation(e.target.value)} />
              <Input label="Education Level" value={educationLevel} onChange={(e) => setEducationLevel(e.target.value)} />
              <Input label="Institution" value={institution} onChange={(e) => setInstitution(e.target.value)} />
              <Input label="Experience Level" value={experienceLevel} onChange={(e) => setExperienceLevel(e.target.value)} />
            </div>

            <Input
              label="Skills (comma-separated)"
              value={skillsText}
              onChange={(e) => setSkillsText(e.target.value)}
            />

            <Input
              label="Target Job Roles (comma-separated)"
              value={targetRolesText}
              onChange={(e) => setTargetRolesText(e.target.value)}
            />

            <div className="cp-onboard-grid">
              <Input
                label="Career Goals"
                value={careerGoals}
                onChange={(e) => setCareerGoals(e.target.value)}
              />
              <Input
                label="Weekly Study Hours"
                type="number"
                min={1}
                max={80}
                value={weeklyStudyHours}
                onChange={(e) => setWeeklyStudyHours(e.target.value)}
              />
            </div>

            <div style={{ display: 'flex', justifyContent: 'flex-end' }}>
              <Button type="submit" variant="primary" loading={saving}>
                <Save size={16} aria-hidden="true" /> Save Profile Changes
              </Button>
            </div>
          </form>
        </Card>
      </div>
    </PageTransition>
  );
}
